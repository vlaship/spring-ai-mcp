package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import dev.vlaship.ai.proposal.assistant.config.ToolEventBridge;
import dev.vlaship.ai.proposal.assistant.config.ToolIterationLoggingAdvisor;
import dev.vlaship.ai.proposal.assistant.dto.AnswerResponse;
import dev.vlaship.ai.proposal.assistant.dto.AnswerStreamEvent;
import dev.vlaship.ai.proposal.assistant.dto.FollowUpSuggestions;
import dev.vlaship.ai.proposal.assistant.dto.PendingToolCallResponse;
import dev.vlaship.ai.proposal.assistant.dto.RagCitationResponse;
import dev.vlaship.ai.proposal.assistant.dto.ToolCallDecisionRequest;
import dev.vlaship.ai.proposal.assistant.dto.ToolCallDecisionsRequest;
import dev.vlaship.ai.proposal.assistant.dto.ToolStreamEvent;
import dev.vlaship.ai.proposal.assistant.model.Chat;
import dev.vlaship.ai.proposal.assistant.repository.ChatRepository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionTextParser;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

@Slf4j
@Service
public class ChatAssistantService {

    private static final int CITATION_SNIPPET_MAX = 160;

    private final FilterExpressionTextParser filterExpressionTextParser = new FilterExpressionTextParser();

    private final ChatClient proposalAssistantChatClient;
    private final ChatClient summarizeClient;
    private final ChatClient suggestClient;
    private final ChatRepository chatRepository;
    private final ChatDirectoryService chatDirectoryService;
    private final PendingToolConfirmationStore pendingToolConfirmationStore;
    private final ToolCallingManager toolCallingManager;
    private final SyncMcpToolCallbackProvider syncMcpToolCallbackProvider;
    private final MultimodalAttachmentService multimodalAttachmentService;

    public ChatAssistantService(
            @Qualifier("proposalAssistantChatClient") ChatClient proposalAssistantChatClient,
            @Qualifier("summarizeClient") ChatClient summarizeClient,
            @Qualifier("suggestClient") ChatClient suggestClient,
            ChatRepository chatRepository,
            ChatDirectoryService chatDirectoryService,
            PendingToolConfirmationStore pendingToolConfirmationStore,
            ToolCallingManager toolCallingManager,
            SyncMcpToolCallbackProvider syncMcpToolCallbackProvider,
            MultimodalAttachmentService multimodalAttachmentService
    ) {
        this.proposalAssistantChatClient = proposalAssistantChatClient;
        this.summarizeClient = summarizeClient;
        this.suggestClient = suggestClient;
        this.chatRepository = chatRepository;
        this.chatDirectoryService = chatDirectoryService;
        this.pendingToolConfirmationStore = pendingToolConfirmationStore;
        this.toolCallingManager = toolCallingManager;
        this.syncMcpToolCallbackProvider = syncMcpToolCallbackProvider;
        this.multimodalAttachmentService = multimodalAttachmentService;
    }

    @Transactional
    public AnswerResponse ask(UUID userId, String question, @Nullable UUID chatId) {
        return ask(userId, question, chatId, null);
    }

    @Transactional
    public AnswerResponse ask(
            UUID userId,
            String question,
            @Nullable UUID chatId,
            @Nullable String ragFilter
    ) {
        log.debug("Processing ask request for userId={} chatId={}", userId, chatId);

        var filterExpression = parseRagFilter(ragFilter);
        var sanitizedQuestion = Objects.requireNonNull(StringUtils.trimToEmpty(question));
        var resolvedChat = resolveChat(chatId, userId);
        var resolvedChatId = Objects.requireNonNull(resolvedChat.chatId());

        var chatResponse = proposalAssistantChatClient
                .prompt()
                .user(sanitizedQuestion)
                .advisors(sessionAndFilter(resolvedChatId, filterExpression))
                .call()
                .chatResponse();

        return toAnswerResponse(userId, resolvedChat, sanitizedQuestion, chatResponse);
    }

    @Transactional
    public AnswerResponse decide(UUID userId, ToolCallDecisionsRequest request) {
        var chatId = request.chatId();
        log.debug("Processing tool-call decisions for userId={} chatId={}", userId, chatId);

        var pending = pendingToolConfirmationStore.find(userId, chatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No pending tool confirmation for chatId=" + chatId
                ));

        var chat = chatDirectoryService.findChat(userId, chatId);
        var decisions = toToolCallDecisions(request.decisions());
        var options = toolCallingOptions();

        ToolExecutionResult executionResult;
        try {
            executionResult = toolCallingManager.executeToolCalls(
                    new Prompt(List.of(), options),
                    pending.reply(),
                    decisions
            );
        } catch (RuntimeException ex) {
            log.error("Failed to apply tool-call decisions for chatId={}", chatId, ex);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }

        pendingToolConfirmationStore.remove(chatId);

        var history = executionResult.conversationHistory();
        if (history.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Empty tool execution history");
        }

        if (executionResult.returnDirect()) {
            var generations = ToolExecutionResult.buildGenerations(executionResult);
            var directAnswer = generations.isEmpty() ? null : generations.getFirst().getOutput().getText();
            return finalizeAnswer(chat, "", directAnswer, List.of());
        }

        var chatResponse = proposalAssistantChatClient
                .prompt()
                .messages(history.getLast())
                .options(options.mutate())
                .advisors(SessionAdvisors.session(chatId.toString()))
                .call()
                .chatResponse();

        return toAnswerResponse(userId, chat, "", chatResponse);
    }

    public Flux<AnswerStreamEvent> askStream(UUID userId, String question, @Nullable UUID chatId) {
        return askStream(userId, question, chatId, null);
    }

    public Flux<AnswerStreamEvent> askStream(
            UUID userId,
            String question,
            @Nullable UUID chatId,
            @Nullable String ragFilter
    ) {
        log.debug("Processing streaming ask request for userId={} chatId={}", userId, chatId);

        var filterExpression = parseRagFilter(ragFilter);
        var sanitizedQuestion = StringUtils.trimToEmpty(question);
        var resolvedChat = resolveChat(chatId, userId);
        var resolvedChatId = Objects.requireNonNull(resolvedChat.chatId());
        Sinks.Many<ToolStreamEvent> toolSink = Sinks.many().unicast().onBackpressureBuffer();
        var toolBridge = new ToolEventBridge(toolSink);

        var stream = proposalAssistantChatClient
                .prompt()
                .user(sanitizedQuestion)
                .advisors(spec -> {
                    sessionAndFilter(resolvedChatId, filterExpression).accept(spec);
                    spec.param(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, toolBridge);
                })
                .stream()
                .chatResponse();

        return mergeAskStream(userId, sanitizedQuestion, resolvedChat, resolvedChatId, toolSink, toolBridge, stream);
    }

    public Flux<AnswerStreamEvent> askMultimodalStream(
            UUID userId,
            @Nullable String question,
            @Nullable UUID chatId,
            @Nullable String ragFilter,
            MultipartFile @Nullable [] files
    ) {
        log.debug("Processing multimodal streaming ask for userId={} chatId={}", userId, chatId);

        var prepared = multimodalAttachmentService.prepare(question, files);
        var filterExpression = parseRagFilter(ragFilter);
        var resolvedChat = resolveChat(chatId, userId);
        var resolvedChatId = Objects.requireNonNull(resolvedChat.chatId());
        Sinks.Many<ToolStreamEvent> toolSink = Sinks.many().unicast().onBackpressureBuffer();
        var toolBridge = new ToolEventBridge(toolSink);

        var stream = proposalAssistantChatClient
                .prompt()
                .user(userSpec -> {
                    userSpec.text(prepared.promptText());
                    if (prepared.hasMedia()) {
                        userSpec.media(prepared.media().toArray(Media[]::new));
                    }
                })
                .advisors(spec -> {
                    sessionAndFilter(resolvedChatId, filterExpression).accept(spec);
                    spec.param(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, toolBridge);
                })
                .stream()
                .chatResponse();

        return mergeAskStream(
                userId,
                prepared.sanitizedQuestion(),
                resolvedChat,
                resolvedChatId,
                toolSink,
                toolBridge,
                stream
        );
    }

    private Flux<AnswerStreamEvent> mergeAskStream(
            UUID userId,
            String sanitizedQuestion,
            Chat resolvedChat,
            UUID resolvedChatId,
            Sinks.Many<ToolStreamEvent> toolSink,
            ToolEventBridge toolBridge,
            Flux<ChatResponse> stream
    ) {
        var builder = new StringBuilder();
        var lastResponse = new java.util.concurrent.atomic.AtomicReference<ChatResponse>();

        var deltas = stream
                .doOnNext(lastResponse::set)
                .mapNotNull(chatResponse -> {
                    var awaiting = ToolCallDecisions.awaitingDecision(chatResponse);
                    if (!awaiting.isEmpty()) {
                        // Keep the paused reply; the completion stage emits the pending event.
                        return null;
                    }
                    var text = extractText(chatResponse);
                    if (StringUtils.isEmpty(text)) {
                        return null;
                    }
                    builder.append(text);
                    return AnswerStreamEvent.delta(resolvedChatId, text);
                })
                .doOnComplete(toolBridge::complete)
                .doOnCancel(toolBridge::completeAbruptly)
                .doOnError(error -> toolBridge.completeAbruptly());

        var toolEvents = toolSink.asFlux()
                .map(event -> AnswerStreamEvent.tool(resolvedChatId, event));

        var live = Flux.merge(deltas, toolEvents);

        var completion = Mono.fromCallable(() -> {
            var chatResponse = lastResponse.get();
            if (chatResponse != null) {
                var awaiting = ToolCallDecisions.awaitingDecision(chatResponse);
                if (!awaiting.isEmpty()) {
                    pendingToolConfirmationStore.put(userId, resolvedChatId, chatResponse);
                    return AnswerStreamEvent.pending(resolvedChatId, toPendingToolCalls(chatResponse, awaiting));
                }
            }

            var finalAnswer = builder.toString();
            var citations = extractCitations(chatResponse);
            var response = finalizeAnswer(resolvedChat, sanitizedQuestion, finalAnswer, citations);
            return AnswerStreamEvent.completed(
                    resolvedChatId,
                    finalAnswer,
                    response.suggestions(),
                    response.citations()
            );
        });

        return Flux
                .concat(
                        Mono.just(AnswerStreamEvent.delta(resolvedChatId, "")),
                        live,
                        completion
                )
                .onErrorResume(ex -> {
                    log.error("Streaming ask request failed for userId={} chatId={}", userId, resolvedChatId, ex);
                    var message = StringUtils.defaultIfBlank(ex.getMessage(), "Unexpected error while contacting the assistant");
                    return Mono.just(AnswerStreamEvent.error(resolvedChatId, message));
                });
    }

    private AnswerResponse toAnswerResponse(
            UUID userId,
            Chat resolvedChat,
            String sanitizedQuestion,
            @Nullable ChatResponse chatResponse
    ) {
        var resolvedChatId = Objects.requireNonNull(resolvedChat.chatId());
        if (chatResponse == null) {
            return AnswerResponse.completed(resolvedChatId, null);
        }

        var awaiting = ToolCallDecisions.awaitingDecision(chatResponse);
        if (!awaiting.isEmpty()) {
            pendingToolConfirmationStore.put(userId, resolvedChatId, chatResponse);
            return AnswerResponse.pending(resolvedChatId, toPendingToolCalls(chatResponse, awaiting));
        }

        return finalizeAnswer(
                resolvedChat,
                sanitizedQuestion,
                extractText(chatResponse),
                extractCitations(chatResponse)
        );
    }

    private List<PendingToolCallResponse> toPendingToolCalls(ChatResponse chatResponse, List<String> awaiting) {
        var message = chatResponse.getResult().getOutput();
        var keys = ToolCallDecisions.toolCallKeys(message);
        var toolCalls = message.getToolCalls();
        var awaitingSet = List.copyOf(awaiting);

        var pending = new ArrayList<PendingToolCallResponse>(toolCalls.size());
        for (int i = 0; i < toolCalls.size(); i++) {
            var key = keys.get(i);
            var toolCall = toolCalls.get(i);
            pending.add(new PendingToolCallResponse(
                    key,
                    toolCall.name(),
                    toolCall.arguments(),
                    awaitingSet.contains(key)
            ));
        }
        return pending;
    }

    private ToolCallDecisions toToolCallDecisions(List<ToolCallDecisionRequest> decisions) {
        var mapped = decisions.stream()
                .map(decision -> Boolean.TRUE.equals(decision.allow())
                        ? ToolCallDecision.allow(decision.key())
                        : StringUtils.isBlank(decision.message())
                        ? ToolCallDecision.deny(decision.key())
                        : ToolCallDecision.deny(decision.key(), decision.message()))
                .toArray(ToolCallDecision[]::new);
        return ToolCallDecisions.of(mapped);
    }

    private ToolCallingChatOptions toolCallingOptions() {
        return ToolCallingChatOptions.builder()
                .toolCallbacks(List.of(syncMcpToolCallbackProvider.getToolCallbacks()))
                .build();
    }

    @Nullable
    private String extractText(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null) {
            return null;
        }
        AssistantMessage output = chatResponse.getResult().getOutput();
        return output != null ? output.getText() : null;
    }

    static List<RagCitationResponse> extractCitations(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getMetadata() == null) {
            return List.of();
        }

        Object raw = chatResponse.getMetadata().get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT);
        if (!(raw instanceof List<?> documents) || documents.isEmpty()) {
            return List.of();
        }

        var citations = new ArrayList<RagCitationResponse>(documents.size());
        for (Object item : documents) {
            if (!(item instanceof Document document)) {
                continue;
            }
            var id = StringUtils.defaultIfBlank(document.getId(), "unknown");
            var metadata = document.getMetadata();
            var title = metadata == null ? null : stringOrNull(metadata.get("title"));
            if (title == null) {
                title = StringUtils.abbreviate(StringUtils.trimToEmpty(document.getText()), 80);
                if (title.isEmpty()) {
                    title = null;
                }
            }
            var snippet = StringUtils.abbreviate(StringUtils.trimToEmpty(document.getText()), CITATION_SNIPPET_MAX);
            citations.add(new RagCitationResponse(id, title, snippet.isEmpty() ? null : snippet));
        }
        return List.copyOf(citations);
    }

    private static @Nullable String stringOrNull(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        var text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    Filter.@Nullable Expression parseRagFilter(@Nullable String ragFilter) {
        var filter = StringUtils.trimToNull(ragFilter);
        if (filter == null) {
            return null;
        }
        try {
            return filterExpressionTextParser.parse(filter);
        } catch (FilterExpressionTextParser.FilterExpressionParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ragFilter: " + filter, ex);
        }
    }

    private static Consumer<ChatClient.AdvisorSpec> sessionAndFilter(
            UUID chatId,
            Filter.@Nullable Expression filterExpression
    ) {
        return spec -> {
            SessionAdvisors.session(chatId.toString()).accept(spec);
            if (filterExpression != null) {
                spec.param(VectorStoreDocumentRetriever.FILTER_EXPRESSION, filterExpression);
            }
        };
    }

    private Chat resolveChat(@Nullable UUID chatId, UUID userId) {
        if (chatId == null) {
            var chat = Chat.newChat(userId);
            log.debug("New chat created for userId={} chatId={}", userId, chat.chatId());
            return chatRepository.save(chat);
        }

        log.debug("Resolving existing userId={} chatId={}", userId, chatId);
        return chatDirectoryService.findChat(userId, chatId);
    }

    private AnswerResponse finalizeAnswer(
            Chat resolvedChat,
            String sanitizedQuestion,
            @Nullable String answer,
            List<RagCitationResponse> citations
    ) {
        var resolvedChatId = Objects.requireNonNull(resolvedChat.chatId());
        if (StringUtils.isBlank(answer)) {
            return AnswerResponse.completed(resolvedChatId, null);
        }

        var chatToSave = resolvedChat;
        if (StringUtils.isBlank(resolvedChat.title())) {
            log.debug("Generating title for userId={} chatId={}", resolvedChat.userId(), resolvedChatId);
            var generatedTitle = summarizeTitle(sanitizedQuestion, answer);
            if (generatedTitle != null) {
                chatToSave = chatToSave.withTitle(generatedTitle);
            }
        }

        if (!chatToSave.equals(resolvedChat)) {
            chatRepository.save(chatToSave);
        }

        var suggestions = suggestFollowUps(sanitizedQuestion, answer);
        return AnswerResponse.completed(
                resolvedChatId,
                answer,
                suggestions.isEmpty() ? null : suggestions,
                citations.isEmpty() ? null : citations
        );
    }

    @Nullable
    private String summarizeTitle(String userMessage, String assistantMessage) {
        var prompt = AssistantConstants.SUMMARY_PROMPT.formatted(
                StringUtils.trimToEmpty(userMessage),
                StringUtils.trimToEmpty(assistantMessage)
        );

        try {
            var candidate = summarizeClient
                    .prompt(prompt)
                    .call()
                    .content();

            if (StringUtils.isBlank(candidate)) {
                return null;
            }

            return StringUtils.abbreviate(
                    candidate.trim(),
                    AssistantConstants.MAX_TITLE_CHARACTERS
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to generate chat title via model. {}", ex.getMessage());
            return null;
        }
    }

    private List<String> suggestFollowUps(String userMessage, String assistantMessage) {
        var prompt = AssistantConstants.SUGGEST_USER_PROMPT.formatted(
                StringUtils.trimToEmpty(userMessage),
                StringUtils.trimToEmpty(assistantMessage)
        );

        try {
            var result = suggestClient
                    .prompt()
                    .user(prompt)
                    .call()
                    .entity(FollowUpSuggestions.class);

            if (result == null || result.suggestions() == null) {
                return List.of();
            }

            return result.suggestions().stream()
                    .map(StringUtils::trimToNull)
                    .filter(Objects::nonNull)
                    .limit(3)
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("Failed to generate follow-up suggestions. {}", ex.getMessage());
            return List.of();
        }
    }
}
