package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import dev.vlaship.ai.proposal.assistant.config.ChartBridge;
import dev.vlaship.ai.proposal.assistant.config.ClientMemoryAdvisor;
import dev.vlaship.ai.proposal.assistant.config.ToolEventBridge;
import dev.vlaship.ai.proposal.assistant.config.ToolIterationLoggingAdvisor;
import dev.vlaship.ai.proposal.assistant.dto.AnswerResponse;
import dev.vlaship.ai.proposal.assistant.dto.AnswerStreamEvent;
import dev.vlaship.ai.proposal.assistant.dto.ChartBlockResponse;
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
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionTextParser;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
    private final ToolCallbackProvider localAssistantTools;
    private final MultimodalAttachmentService multimodalAttachmentService;
    private final AdvisorMemoryService advisorMemoryService;
    private final ObjectMapper objectMapper;

    public ChatAssistantService(
            @Qualifier("proposalAssistantChatClient") ChatClient proposalAssistantChatClient,
            @Qualifier("summarizeClient") ChatClient summarizeClient,
            @Qualifier("suggestClient") ChatClient suggestClient,
            ChatRepository chatRepository,
            ChatDirectoryService chatDirectoryService,
            PendingToolConfirmationStore pendingToolConfirmationStore,
            ToolCallingManager toolCallingManager,
            SyncMcpToolCallbackProvider syncMcpToolCallbackProvider,
            @Qualifier("localAssistantTools") ToolCallbackProvider localAssistantTools,
            MultimodalAttachmentService multimodalAttachmentService,
            AdvisorMemoryService advisorMemoryService,
            ObjectMapper objectMapper
    ) {
        this.proposalAssistantChatClient = proposalAssistantChatClient;
        this.summarizeClient = summarizeClient;
        this.suggestClient = suggestClient;
        this.chatRepository = chatRepository;
        this.chatDirectoryService = chatDirectoryService;
        this.pendingToolConfirmationStore = pendingToolConfirmationStore;
        this.toolCallingManager = toolCallingManager;
        this.syncMcpToolCallbackProvider = syncMcpToolCallbackProvider;
        this.localAssistantTools = localAssistantTools;
        this.multimodalAttachmentService = multimodalAttachmentService;
        this.advisorMemoryService = advisorMemoryService;
        this.objectMapper = objectMapper;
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
        var chartBridge = new ChartBridge();

        var chatResponse = proposalAssistantChatClient
                .prompt()
                .user(sanitizedQuestion)
                .toolContext(chartToolContext(chartBridge))
                .advisors(sessionAndFilter(userId, resolvedChatId, filterExpression))
                .call()
                .chatResponse();

        return toAnswerResponse(userId, resolvedChat, sanitizedQuestion, chatResponse, chartBridge);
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
        persistDenyReasons(userId, pending.reply(), request.decisions());

        var history = executionResult.conversationHistory();
        if (history.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Empty tool execution history");
        }

        if (executionResult.returnDirect()) {
            var generations = ToolExecutionResult.buildGenerations(executionResult);
            var directAnswer = generations.isEmpty() ? null : generations.getFirst().getOutput().getText();
            return finalizeAnswer(chat, "", directAnswer, List.of(), List.of());
        }

        var clientId = extractClientId(pending.reply());
        var chartBridge = new ChartBridge();
        var chatResponse = proposalAssistantChatClient
                .prompt()
                .messages(history.getLast())
                .options(options.mutate())
                .toolContext(chartToolContext(chartBridge))
                .advisors(sessionAndFilter(userId, chatId, null, clientId))
                .call()
                .chatResponse();

        return toAnswerResponse(userId, chat, "", chatResponse, chartBridge);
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
        var chartBridge = new ChartBridge();

        var stream = proposalAssistantChatClient
                .prompt()
                .user(sanitizedQuestion)
                .toolContext(chartToolContext(chartBridge))
                .advisors(spec -> {
                    sessionAndFilter(userId, resolvedChatId, filterExpression).accept(spec);
                    spec.param(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, toolBridge);
                })
                .stream()
                .chatResponse();

        return mergeAskStream(
                userId, sanitizedQuestion, resolvedChat, resolvedChatId, toolSink, toolBridge, chartBridge, stream
        );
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
        var chartBridge = new ChartBridge();

        var stream = proposalAssistantChatClient
                .prompt()
                .user(userSpec -> {
                    userSpec.text(prepared.promptText());
                    if (prepared.hasMedia()) {
                        userSpec.media(prepared.media().toArray(Media[]::new));
                    }
                })
                .toolContext(chartToolContext(chartBridge))
                .advisors(spec -> {
                    sessionAndFilter(userId, resolvedChatId, filterExpression).accept(spec);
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
                chartBridge,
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
            ChartBridge chartBridge,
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
            var charts = chartBridge.snapshot();
            var response = finalizeAnswer(resolvedChat, sanitizedQuestion, finalAnswer, citations, charts);
            return AnswerStreamEvent.completed(
                    resolvedChatId,
                    finalAnswer,
                    response.suggestions(),
                    response.citations(),
                    response.charts()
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
            @Nullable ChatResponse chatResponse,
            ChartBridge chartBridge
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
                extractCitations(chatResponse),
                chartBridge.snapshot()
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
        var callbacks = new ArrayList<ToolCallback>();
        callbacks.addAll(Arrays.asList(syncMcpToolCallbackProvider.getToolCallbacks()));
        callbacks.addAll(Arrays.asList(localAssistantTools.getToolCallbacks()));
        return ToolCallingChatOptions.builder()
                .toolCallbacks(callbacks)
                .build();
    }

    private static Map<String, Object> chartToolContext(ChartBridge chartBridge) {
        return Map.of(ChartBridge.TOOL_CONTEXT_KEY, chartBridge);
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
            UUID userId,
            UUID chatId,
            Filter.@Nullable Expression filterExpression
    ) {
        return sessionAndFilter(userId, chatId, filterExpression, null);
    }

    private static Consumer<ChatClient.AdvisorSpec> sessionAndFilter(
            UUID userId,
            UUID chatId,
            Filter.@Nullable Expression filterExpression,
            @Nullable String clientId
    ) {
        return spec -> {
            SessionAdvisors.session(chatId.toString()).accept(spec);
            spec.param(ClientMemoryAdvisor.USER_ID_KEY, userId);
            if (StringUtils.isNotBlank(clientId)) {
                spec.param(ClientMemoryAdvisor.CLIENT_ID_KEY, clientId);
            }
            if (filterExpression != null) {
                spec.param(VectorStoreDocumentRetriever.FILTER_EXPRESSION, filterExpression);
            }
        };
    }

    private void persistDenyReasons(
            UUID userId,
            ChatResponse pendingReply,
            List<ToolCallDecisionRequest> decisions
    ) {
        for (var decision : decisions) {
            if (Boolean.TRUE.equals(decision.allow())) {
                continue;
            }
            var message = StringUtils.trimToNull(decision.message());
            if (message == null) {
                continue;
            }
            var clientId = extractClientIdForDecision(pendingReply, decision.key());
            try {
                advisorMemoryService.saveDenyReason(userId, clientId, message);
            } catch (RuntimeException ex) {
                log.warn("Failed to persist deny reason for userId={}", userId, ex);
            }
        }
    }

    @Nullable
    String extractClientId(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null) {
            return null;
        }
        var output = chatResponse.getResult().getOutput();
        if (output == null || output.getToolCalls() == null || output.getToolCalls().isEmpty()) {
            return null;
        }
        for (var toolCall : output.getToolCalls()) {
            var clientId = extractClientIdFromArguments(toolCall.arguments());
            if (clientId != null) {
                return clientId;
            }
        }
        return null;
    }

    @Nullable
    String extractClientIdForDecision(@Nullable ChatResponse chatResponse, @Nullable String decisionKey) {
        if (chatResponse == null || chatResponse.getResult() == null) {
            return null;
        }
        var output = chatResponse.getResult().getOutput();
        if (output == null || output.getToolCalls() == null || output.getToolCalls().isEmpty()) {
            return null;
        }
        var toolCalls = output.getToolCalls();
        if (StringUtils.isNotBlank(decisionKey)) {
            var keys = ToolCallDecisions.toolCallKeys(output);
            for (int i = 0; i < toolCalls.size() && i < keys.size(); i++) {
                if (decisionKey.equals(keys.get(i))) {
                    var matched = extractClientIdFromArguments(toolCalls.get(i).arguments());
                    if (matched != null) {
                        return matched;
                    }
                    break;
                }
            }
        }
        return extractClientId(chatResponse);
    }

    @Nullable
    String extractClientIdFromArguments(@Nullable String argumentsJson) {
        if (StringUtils.isBlank(argumentsJson)) {
            return null;
        }
        try {
            var root = objectMapper.readTree(argumentsJson);
            var direct = firstClientId(root);
            if (direct != null) {
                return direct;
            }
            return firstClientId(root.path("request"));
        } catch (RuntimeException ex) {
            log.debug("Failed to parse tool-call arguments for client id", ex);
            return null;
        }
    }

    private static @Nullable String firstClientId(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        var clientId = textValue(node.get("clientId"));
        if (clientId != null) {
            return clientId;
        }
        var client = node.get("client");
        if (client == null || client.isNull() || client.isMissingNode()) {
            return null;
        }
        if (client.isTextual()) {
            return StringUtils.trimToNull(client.asString());
        }
        return textValue(client.get("id"));
    }

    private static @Nullable String textValue(@Nullable JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode() || !node.isValueNode()) {
            return null;
        }
        return StringUtils.trimToNull(node.asString());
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
            List<RagCitationResponse> citations,
            List<ChartBlockResponse> charts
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
                citations.isEmpty() ? null : citations,
                charts.isEmpty() ? null : charts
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
