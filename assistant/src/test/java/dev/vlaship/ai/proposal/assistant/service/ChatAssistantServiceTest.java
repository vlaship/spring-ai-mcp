package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.config.ChartBridge;
import dev.vlaship.ai.proposal.assistant.config.ClientMemoryAdvisor;
import dev.vlaship.ai.proposal.assistant.config.ToolEventBridge;
import dev.vlaship.ai.proposal.assistant.config.ToolIterationLoggingAdvisor;
import dev.vlaship.ai.proposal.assistant.dto.AnswerStreamEvent;
import dev.vlaship.ai.proposal.assistant.dto.ChartBlockResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChartSegmentResponse;
import dev.vlaship.ai.proposal.assistant.dto.FollowUpSuggestions;
import dev.vlaship.ai.proposal.assistant.dto.ToolCallDecisionRequest;
import dev.vlaship.ai.proposal.assistant.dto.ToolCallDecisionsRequest;
import dev.vlaship.ai.proposal.assistant.dto.ToolStreamEvent;
import dev.vlaship.ai.proposal.assistant.model.Chat;
import dev.vlaship.ai.proposal.assistant.repository.ChatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.MimeTypeUtils;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.model.tool.ToolCallDecision;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatAssistantServiceTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient proposalAssistantChatClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient summarizeClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient suggestClient;

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private ChatDirectoryService chatDirectoryService;

    @Mock
    private PendingToolConfirmationStore pendingToolConfirmationStore;

    @Mock
    private ToolCallingManager toolCallingManager;

    @Mock
    private SyncMcpToolCallbackProvider syncMcpToolCallbackProvider;

    @Mock
    private org.springframework.ai.tool.ToolCallbackProvider localAssistantTools;

    @Mock
    private MultimodalAttachmentService multimodalAttachmentService;

    @Mock
    private AdvisorMemoryService advisorMemoryService;

    private ChatAssistantService service;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(localAssistantTools.getToolCallbacks())
                .thenReturn(new org.springframework.ai.tool.ToolCallback[0]);
        org.mockito.Mockito.lenient().when(syncMcpToolCallbackProvider.getToolCallbacks())
                .thenReturn(new org.springframework.ai.tool.ToolCallback[0]);
        service = new ChatAssistantService(
                proposalAssistantChatClient,
                summarizeClient,
                suggestClient,
                chatRepository,
                chatDirectoryService,
                pendingToolConfirmationStore,
                toolCallingManager,
                syncMcpToolCallbackProvider,
                localAssistantTools,
                multimodalAttachmentService,
                advisorMemoryService,
                JsonMapper.builder().build()
        );
    }

    @Test
    void extractClientIdReadsNestedCreateProposalRequest() {
        var reply = toolCallResponse("createProposal", """
                {"request":{"client":{"id":"C-FA01-1","name":"Client One"},"amount":{"currency":"USD","value":50000}}}
                """);

        assertThat(service.extractClientId(reply)).isEqualTo("C-FA01-1");
        assertThat(service.extractClientIdFromArguments("""
                {"client":{"id":"C2","name":"Two"}}
                """)).isEqualTo("C2");
        assertThat(service.extractClientIdFromArguments("""
                {"clientId":"C3"}
                """)).isEqualTo("C3");
    }

    @Test
    void decidePersistsDenyNoteAfterSuccessfulToolExecution() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var chat = new Chat(chatId, userId, "Title", Instant.now());
        var pendingReply = toolCallResponse("createProposal", """
                {"request":{"client":{"id":"C-FA01-1","name":"Client One"}}}
                """);
        var pending = new PendingToolConfirmationStore.PendingConfirmation(userId, chatId, pendingReply);

        when(pendingToolConfirmationStore.find(userId, chatId)).thenReturn(Optional.of(pending));
        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(chat);
        when(syncMcpToolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        when(toolCallingManager.executeToolCalls(any(Prompt.class), eq(pendingReply), any(ToolCallDecisions.class)))
                .thenReturn(ToolExecutionResult.builder()
                        .conversationHistory(List.of(new AssistantMessage("Denied.")))
                        .returnDirect(true)
                        .build());

        var response = service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(new ToolCallDecisionRequest("call_1", false, "Check the amount"))
        ));

        assertThat(response.chatId()).isEqualTo(chatId);
        verify(advisorMemoryService).saveDenyReason(userId, "C-FA01-1", "Check the amount");
        verify(pendingToolConfirmationStore).remove(chatId);
        verify(proposalAssistantChatClient, never()).prompt();
    }

    @Test
    void decideSkipsBlankDenyNotesAndAllowDecisions() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var chat = new Chat(chatId, userId, "Title", Instant.now());
        var pendingReply = toolCallResponse("createProposal", """
                {"client":{"id":"C1"}}
                """);
        var pending = new PendingToolConfirmationStore.PendingConfirmation(userId, chatId, pendingReply);

        when(pendingToolConfirmationStore.find(userId, chatId)).thenReturn(Optional.of(pending));
        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(chat);
        when(syncMcpToolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        when(toolCallingManager.executeToolCalls(any(Prompt.class), eq(pendingReply), any(ToolCallDecisions.class)))
                .thenReturn(ToolExecutionResult.builder()
                        .conversationHistory(List.of(new AssistantMessage("ok")))
                        .returnDirect(true)
                        .build());

        service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(
                        new ToolCallDecisionRequest("call_1", true, null),
                        new ToolCallDecisionRequest("call_2", false, "  ")
                )
        ));

        verify(advisorMemoryService, never()).saveDenyReason(any(), any(), any());
    }

    @Test
    void decideContinuationPassesClientMemoryAdvisorParams() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var chat = new Chat(chatId, userId, "Title", Instant.now());
        var pendingReply = toolCallResponse("createProposal", """
                {"request":{"client":{"id":"C-FA01-1","name":"Client One"}}}
                """);
        var pending = new PendingToolConfirmationStore.PendingConfirmation(userId, chatId, pendingReply);
        var toolResultMessage = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(
                        "call_1", "createProposal", "{\"id\":\"P1\"}"
                )))
                .build();
        ArgumentCaptor<Consumer<ChatClient.AdvisorSpec>> advisorsCaptor =
                ArgumentCaptor.forClass(Consumer.class);

        when(pendingToolConfirmationStore.find(userId, chatId)).thenReturn(Optional.of(pending));
        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(chat);
        when(syncMcpToolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        when(toolCallingManager.executeToolCalls(any(Prompt.class), eq(pendingReply), any(ToolCallDecisions.class)))
                .thenReturn(ToolExecutionResult.builder()
                        .conversationHistory(List.of(
                                pendingReply.getResult().getOutput(),
                                toolResultMessage
                        ))
                        .build());
        when(proposalAssistantChatClient.prompt()
                .messages(ArgumentMatchers.<Message>any())
                .options(any())
                .toolContext(any())
                .advisors(advisorsCaptor.capture())
                .call()
                .chatResponse())
                .thenReturn(textResponse("Proposal created"));

        var response = service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(new ToolCallDecisionRequest("call_1", true, null))
        ));

        assertThat(response.answer()).isEqualTo("Proposal created");
        var spec = mock(ChatClient.AdvisorSpec.class);
        when(spec.param(anyString(), any())).thenReturn(spec);
        advisorsCaptor.getValue().accept(spec);
        verify(spec).param(ClientMemoryAdvisor.USER_ID_KEY, userId);
        verify(spec).param(ClientMemoryAdvisor.CLIENT_ID_KEY, "C-FA01-1");
    }

    private static ChatResponse toolCallResponse(String name, String arguments) {
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", name, arguments);
        var message = AssistantMessage.builder().content("").toolCalls(List.of(toolCall)).build();
        return new ChatResponse(List.of(new Generation(message)));
    }

    @Test
    void askCreatesChatAndGeneratesTitle() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, null, Instant.now());
        var chatResponse = textResponse("Recommended Moderate Portfolio");

        when(chatRepository.save(any(Chat.class))).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);
        when(summarizeClient.prompt(anyString()).call().content())
                .thenReturn("Moderate Portfolio Plan");
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of(
                        "Validate suitability",
                        "Compare models",
                        "Explain for client"
                )));

        var response = service.ask(userId, "Create a proposal for client", null);

        assertThat(response.chatId()).isEqualTo(chatId);
        assertThat(response.answer()).isEqualTo("Recommended Moderate Portfolio");
        assertThat(response.pendingToolCalls()).isNull();
        assertThat(response.suggestions()).containsExactly(
                "Validate suitability",
                "Compare models",
                "Explain for client"
        );
        verify(chatRepository).save(savedChat.withTitle("Moderate Portfolio Plan"));
    }

    @Test
    void askReturnsPendingToolCallsWhenConfirmationRequired() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{\"amount\":50000}");
        var assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var chatResponse = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);

        var response = service.ask(userId, "Create the proposal", chatId);

        assertThat(response.answer()).isNull();
        assertThat(response.pendingToolCalls()).hasSize(1);
        assertThat(response.pendingToolCalls().getFirst().key()).isEqualTo("call_1");
        assertThat(response.pendingToolCalls().getFirst().name()).isEqualTo("createProposal");
        assertThat(response.pendingToolCalls().getFirst().requiresConfirmation()).isTrue();
        verify(pendingToolConfirmationStore).put(userId, chatId, chatResponse);
    }

    @Test
    void decideAllowsPendingToolCallAndContinues() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var chat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{}");
        var pausedAssistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var paused = ChatResponse.builder()
                .generations(List.of(new Generation(pausedAssistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();
        var toolResultMessage = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(
                        "call_1", "createProposal", "{\"id\":\"P1\"}"
                )))
                .build();
        var executionResult = ToolExecutionResult.builder()
                .conversationHistory(List.of(pausedAssistant, toolResultMessage))
                .build();
        var continued = textResponse("Proposal P1 created");

        when(pendingToolConfirmationStore.find(userId, chatId))
                .thenReturn(Optional.of(new PendingToolConfirmationStore.PendingConfirmation(userId, chatId, paused)));
        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(chat);
        when(syncMcpToolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        when(toolCallingManager.executeToolCalls(any(Prompt.class), eq(paused), any(ToolCallDecisions.class)))
                .thenReturn(executionResult);
        when(proposalAssistantChatClient.prompt()
                .messages(ArgumentMatchers.<Message>any())
                .options(any())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any())
                .call()
                .chatResponse())
                .thenReturn(continued);

        var response = service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(new ToolCallDecisionRequest("call_1", true, null))
        ));

        assertThat(response.answer()).isEqualTo("Proposal P1 created");
        verify(pendingToolConfirmationStore).remove(chatId);
        verify(toolCallingManager).executeToolCalls(
                any(Prompt.class),
                eq(paused),
                eq(ToolCallDecisions.of(ToolCallDecision.allow("call_1")))
        );
    }

    @Test
    void decideThrowsWhenNoPendingConfirmation() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        when(pendingToolConfirmationStore.find(userId, chatId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(new ToolCallDecisionRequest("call_1", true, null))
        ))).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void askStreamEmitsDeltaAndCompletedEvents() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing Proposal", Instant.now());

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.just(
                        textResponse("Hello "),
                        textResponse("Advisor")
                ));
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of("Validate suitability", "Compare models")));

        var events = service.askStream(userId, "Summarize portfolio", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events).hasSize(4);
        assertThat(events).extracting(AnswerStreamEvent::done)
                .containsExactly(false, false, false, true);
        assertThat(events).extracting(AnswerStreamEvent::delta)
                .containsExactly("", "Hello ", "Advisor", null);
        assertThat(events.getLast().answer()).isEqualTo("Hello Advisor");
        assertThat(events.getLast().pendingToolCalls()).isNull();
        assertThat(events.getLast().suggestions()).containsExactly("Validate suitability", "Compare models");
    }

    @Test
    @SuppressWarnings("unchecked")
    void askMultimodalStreamAttachesImageMediaAndCompletes() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        var image = new Media(MimeTypeUtils.IMAGE_PNG, new ByteArrayResource(new byte[]{1, 2, 3}));
        var prepared = new MultimodalAttachmentService.PreparedMultimodalPrompt(
                "Compare\n[file: holdings.png]",
                "Compare\n\nAttached image: holdings.png",
                List.of(image)
        );
        var file = new MockMultipartFile("files", "holdings.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1, 2, 3});

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(multimodalAttachmentService.prepare(eq("Compare"), any())).thenReturn(prepared);
        when(proposalAssistantChatClient.prompt()
                .user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any())
                .stream()
                .chatResponse())
                .thenReturn(Flux.just(textResponse("Looks like R2-M1")));
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of("Validate suitability")));

        var events = service.askMultimodalStream(userId, "Compare", chatId, null, new MockMultipartFile[]{file})
                .collectList()
                .block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().answer()).isEqualTo("Looks like R2-M1");
        assertThat(events.getLast().suggestions()).containsExactly("Validate suitability");
        verify(multimodalAttachmentService).prepare(eq("Compare"), any());
    }

    @Test
    void askMultimodalStreamPdfPathHasNoMediaAndPreservesSuggestions() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        var prepared = new MultimodalAttachmentService.PreparedMultimodalPrompt(
                "Compare\n[file: statement.pdf]",
                "Compare\n\n<data>\nPDF: statement.pdf\nHello\n</data>",
                List.of()
        );
        var file = new MockMultipartFile("files", "statement.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[]{1});

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(multimodalAttachmentService.prepare(eq("Compare"), any())).thenReturn(prepared);
        when(proposalAssistantChatClient.prompt()
                .user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any())
                .stream()
                .chatResponse())
                .thenReturn(Flux.just(textResponse("PDF compared")));
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of("Explain for client")));

        var events = service.askMultimodalStream(userId, "Compare", chatId, null, new MockMultipartFile[]{file})
                .collectList()
                .block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().answer()).isEqualTo("PDF compared");
        assertThat(events.getLast().suggestions()).containsExactly("Explain for client");
        assertThat(prepared.hasMedia()).isFalse();
    }

    @Test
    void askOmitsSuggestionsWhenPendingToolCallsExist() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{\"amount\":50000}");
        var assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var chatResponse = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);

        var response = service.ask(userId, "Create the proposal", chatId);

        assertThat(response.pendingToolCalls()).hasSize(1);
        assertThat(response.suggestions()).isNull();
        verify(suggestClient, org.mockito.Mockito.never()).prompt();
    }

    @Test
    void askFailsSoftWhenSuggestClientThrows() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Titled", Instant.now());
        var chatResponse = textResponse("Recommended Moderate Portfolio");

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenThrow(new RuntimeException("model down"));

        var response = service.ask(userId, "Create a proposal for client", chatId);

        assertThat(response.answer()).isEqualTo("Recommended Moderate Portfolio");
        assertThat(response.suggestions()).isNull();
    }

    @Test
    void askStreamPassesToolEventBridgeAndInterleavesToolEvents() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing Proposal", Instant.now());
        AtomicReference<ToolEventBridge> bridgeRef = new AtomicReference<>();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<ChatClient.AdvisorSpec>> advisorsCaptor =
                ArgumentCaptor.forClass(Consumer.class);

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(advisorsCaptor.capture())
                .stream()
                .chatResponse())
                .thenAnswer(invocation -> {
                    var spec = mock(ChatClient.AdvisorSpec.class, Answers.RETURNS_DEEP_STUBS);
                    doAnswer(paramInvocation -> {
                        if (ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY.equals(paramInvocation.getArgument(0))) {
                            bridgeRef.set(paramInvocation.getArgument(1));
                        }
                        return spec;
                    }).when(spec).param(anyString(), any());
                    advisorsCaptor.getValue().accept(spec);

                    return Flux.<ChatResponse>create(emitter -> {
                        var bridge = bridgeRef.get();
                        assertThat(bridge).isNotNull();
                        bridge.startTools(List.of("getAccountsByClient"));
                        emitter.next(textResponse("Hello "));
                        bridge.onIterationStart();
                        emitter.next(textResponse("Advisor"));
                        emitter.complete();
                    });
                });
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of("Next step")));

        var events = service.askStream(userId, "List accounts", chatId).collectList().block();

        assertThat(bridgeRef.get()).isInstanceOf(ToolEventBridge.class);
        assertThat(events).isNotNull();
        assertThat(events.stream().anyMatch(e -> e.toolEvent() != null
                && ToolStreamEvent.PHASE_STARTED.equals(e.toolEvent().phase()))).isTrue();
        assertThat(events.stream().anyMatch(e -> e.toolEvent() != null
                && ToolStreamEvent.PHASE_FINISHED.equals(e.toolEvent().phase()))).isTrue();
        assertThat(events.stream().filter(e -> e.delta() != null && !e.delta().isEmpty())
                .map(AnswerStreamEvent::delta))
                .containsExactly("Hello ", "Advisor");
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().answer()).isEqualTo("Hello Advisor");
    }

    @Test
    void askStreamCompletesOnUpstreamErrorWithoutHanging() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.error(new RuntimeException("upstream down")));

        var events = service.askStream(userId, "Hello", chatId)
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(events).isNotNull();
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().error()).contains("upstream down");
        verify(suggestClient, never()).prompt();
    }

    @Test
    void askStreamCancelDoesNotFinalizeAnswer() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.just(textResponse("Partial")).concatWith(Flux.never()));

        var disposable = service.askStream(userId, "Hello", chatId).subscribe();
        disposable.dispose();

        verify(suggestClient, never()).prompt();
    }

    @Test
    void askReturnsCitationsFromDocumentContext() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        var document = new Document(
                "doc-1",
                "Prioritize capital preservation with investment-grade fixed income.",
                Map.of("title", "Conservative Portfolio Guidelines", "category", "Risk Policy")
        );
        var chatResponse = ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage("Use conservative guidelines."))))
                .metadata(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of(document))
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        var response = service.ask(userId, "What is conservative guidance?", chatId, "category == 'Risk Policy'");

        assertThat(response.citations()).hasSize(1);
        assertThat(response.citations().getFirst().id()).isEqualTo("doc-1");
        assertThat(response.citations().getFirst().title()).isEqualTo("Conservative Portfolio Guidelines");
        assertThat(response.citations().getFirst().snippet()).contains("capital preservation");
    }

    @Test
    void extractCitationsIgnoresMissingDocumentContext() {
        assertThat(ChatAssistantService.extractCitations(textResponse("ok"))).isEmpty();
        assertThat(ChatAssistantService.extractCitations(null)).isEmpty();
    }

    @Test
    void askRejectsInvalidRagFilterBeforeCallingModel() {
        var userId = UUID.randomUUID();

        assertThatThrownBy(() -> service.ask(userId, "Hello", null, "category ==="))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(400));

        verify(proposalAssistantChatClient, never()).prompt();
        verify(chatRepository, never()).save(any(Chat.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void askPassesParsedRagFilterToAdvisorSpec() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        var chatResponse = textResponse("Filtered answer");
        ArgumentCaptor<Consumer<ChatClient.AdvisorSpec>> captor = ArgumentCaptor.forClass(Consumer.class);

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(captor.capture()).call().chatResponse())
                .thenReturn(chatResponse);
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        service.ask(userId, "What is conservative guidance?", chatId, "category == 'Risk Policy'");

        var spec = mock(ChatClient.AdvisorSpec.class);
        when(spec.param(anyString(), any())).thenReturn(spec);
        captor.getValue().accept(spec);

        var filterCaptor = ArgumentCaptor.forClass(Object.class);
        verify(spec).param(eq(VectorStoreDocumentRetriever.FILTER_EXPRESSION), filterCaptor.capture());
        assertThat(filterCaptor.getValue()).isInstanceOf(Filter.Expression.class);
    }

    @Test
    void parseRagFilterAcceptsValidExpression() {
        var expression = service.parseRagFilter("category == 'Risk Policy'");
        assertThat(expression).isInstanceOf(Filter.Expression.class);
        assertThat(service.parseRagFilter("   ")).isNull();
        assertThat(service.parseRagFilter(null)).isNull();
    }

    @Test
    void askStreamEmitsCitationsOnCompletedEvent() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        var document = new Document(
                "doc-1",
                "Prioritize capital preservation.",
                Map.of("title", "Conservative Portfolio Guidelines")
        );
        var withDocs = ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage("Use conservative guidelines."))))
                .metadata(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of(document))
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.just(withDocs));
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        var events = service.askStream(userId, "Conservative?", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().pendingToolCalls()).isNull();
        assertThat(events.getLast().citations()).hasSize(1);
        assertThat(events.getLast().citations().getFirst().id()).isEqualTo("doc-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void askReturnsChartsCollectedFromChartBridge() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        ArgumentCaptor<Map<String, Object>> toolContextCaptor = ArgumentCaptor.forClass(Map.class);

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(toolContextCaptor.capture())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenAnswer(invocation -> {
                    var bridge = (ChartBridge) toolContextCaptor.getValue().get(ChartBridge.TOOL_CONTEXT_KEY);
                    bridge.add(new ChartBlockResponse(
                            "bar",
                            "Allocation",
                            List.of(new ChartSegmentResponse("Equity", 60.0, null))
                    ));
                    return textResponse("Here is the mix");
                });
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        var response = service.ask(userId, "Show allocation", chatId);

        assertThat(response.pendingToolCalls()).isNull();
        assertThat(response.charts()).hasSize(1);
        assertThat(response.charts().getFirst().title()).isEqualTo("Allocation");
        assertThat(response.charts().getFirst().segments().getFirst().label()).isEqualTo("Equity");
    }

    @Test
    void askOmitsChartsWhenPendingToolCallsExist() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{\"amount\":50000}");
        var assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var chatResponse = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().chatResponse())
                .thenReturn(chatResponse);

        var response = service.ask(userId, "Create the proposal", chatId);

        assertThat(response.pendingToolCalls()).isNotEmpty();
        assertThat(response.charts()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void askStreamEmitsChartsOnCompletedEvent() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        ArgumentCaptor<Map<String, Object>> toolContextCaptor = ArgumentCaptor.forClass(Map.class);

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(toolContextCaptor.capture())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenAnswer(invocation -> {
                    var bridge = (ChartBridge) toolContextCaptor.getValue().get(ChartBridge.TOOL_CONTEXT_KEY);
                    bridge.add(new ChartBlockResponse(
                            "donut",
                            "Mix",
                            List.of(new ChartSegmentResponse("Cash", 10.0, null))
                    ));
                    return Flux.just(textResponse("Donut ready"));
                });
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        var events = service.askStream(userId, "Show mix", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().pendingToolCalls()).isNull();
        assertThat(events.getLast().charts()).hasSize(1);
        assertThat(events.getLast().charts().getFirst().title()).isEqualTo("Mix");
    }

    @Test
    void askStreamOmitsChartsWhenPendingToolCallsExist() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{\"amount\":50000}");
        var assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var pending = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.just(pending));

        var events = service.askStream(userId, "Create proposal", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().pendingToolCalls()).isNotEmpty();
        assertThat(events.getLast().charts()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void decidePassesLocalAndMcpCallbacksAndReturnsContinuationCharts() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var chat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{}");
        var pausedAssistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var paused = ChatResponse.builder()
                .generations(List.of(new Generation(pausedAssistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                        .build())
                .build();
        var toolResultMessage = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(
                        "call_1", "createProposal", "{\"id\":\"P1\"}"
                )))
                .build();
        var executionResult = ToolExecutionResult.builder()
                .conversationHistory(List.of(pausedAssistant, toolResultMessage))
                .build();
        var mcpCallback = mock(ToolCallback.class);
        var localCallback = mock(ToolCallback.class);
        ArgumentCaptor<Map<String, Object>> toolContextCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);

        when(pendingToolConfirmationStore.find(userId, chatId))
                .thenReturn(Optional.of(new PendingToolConfirmationStore.PendingConfirmation(userId, chatId, paused)));
        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(chat);
        when(syncMcpToolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[]{mcpCallback});
        when(localAssistantTools.getToolCallbacks()).thenReturn(new ToolCallback[]{localCallback});
        when(toolCallingManager.executeToolCalls(promptCaptor.capture(), eq(paused), any(ToolCallDecisions.class)))
                .thenReturn(executionResult);
        when(proposalAssistantChatClient.prompt()
                .messages(ArgumentMatchers.<Message>any())
                .options(any())
                .toolContext(toolContextCaptor.capture())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any())
                .call()
                .chatResponse())
                .thenAnswer(invocation -> {
                    var bridge = (ChartBridge) toolContextCaptor.getValue().get(ChartBridge.TOOL_CONTEXT_KEY);
                    bridge.add(new ChartBlockResponse(
                            "bar",
                            "After allow",
                            List.of(new ChartSegmentResponse("Bond", 40.0, null))
                    ));
                    return textResponse("Proposal P1 created");
                });
        when(suggestClient.prompt().user(anyString()).call().entity(FollowUpSuggestions.class))
                .thenReturn(new FollowUpSuggestions(List.of()));

        var response = service.decide(userId, new ToolCallDecisionsRequest(
                chatId,
                List.of(new ToolCallDecisionRequest("call_1", true, null))
        ));

        var options = (ToolCallingChatOptions) promptCaptor.getValue().getOptions();
        assertThat(options.getToolCallbacks()).containsExactly(mcpCallback, localCallback);
        assertThat(response.answer()).isEqualTo("Proposal P1 created");
        assertThat(response.charts()).hasSize(1);
        assertThat(response.charts().getFirst().title()).isEqualTo("After allow");
    }

    @Test
    void askStreamOmitsCitationsWhenPendingToolCallsExist() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing", Instant.now());
        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{\"amount\":50000}");
        var assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();
        var document = new Document("doc-1", "Should not surface", Map.of("title", "Hidden"));
        var pending = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .metadata(ChatResponseMetadata.builder()
                        .metadata(Map.of(
                                ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1"),
                                RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of(document)
                        ))
                        .build())
                .build();

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .toolContext(any())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().chatResponse())
                .thenReturn(Flux.just(pending));

        var events = service.askStream(userId, "Create proposal", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events.getLast().done()).isTrue();
        assertThat(events.getLast().pendingToolCalls()).isNotEmpty();
        assertThat(events.getLast().citations()).isNull();
        verify(suggestClient, never()).prompt();
    }

    private static ChatResponse textResponse(String text) {
        return ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage(text))))
                .build();
    }
}
