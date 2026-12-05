package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.dto.ToolStreamEvent;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallConfirmationPolicy;
import org.springframework.ai.model.tool.ToolCallDecisions;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ToolIterationLoggingAdvisorTest {

    private static final ToolCallConfirmationPolicy CREATE_PROPOSAL_POLICY =
            (toolCall, toolMetadata) -> AssistantConfiguration.isCreateProposalTool(toolCall.name());

    @Test
    void orderIsInsideToolCallingLoop() {
        var advisor = new ToolIterationLoggingAdvisor();
        assertThat(advisor.getOrder()).isGreaterThan(ToolCallingAdvisor.DEFAULT_ORDER);
        assertThat(advisor.getName()).isEqualTo("ToolIterationLoggingAdvisor");
    }

    @Test
    void adviseCallDelegatesToChainWithoutBridge() {
        var advisor = new ToolIterationLoggingAdvisor();
        var request = ChatClientRequest.builder()
                .prompt(new Prompt("hello"))
                .context(Map.of())
                .build();
        var response = ChatClientResponse.builder()
                .chatResponse(textResponse("ok"))
                .context(Map.of())
                .build();
        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request)).thenReturn(response);

        var result = advisor.adviseCall(request, chain);

        assertThat(result).isSameAs(response);
        verify(chain).nextCall(request);
    }

    @Test
    void adviseCallEmitsStartedAndFinishedAcrossIterations() {
        var advisor = new ToolIterationLoggingAdvisor();
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "getAccountsByClient", "{}");
        var toolResponse = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(toolCall)))
                .context(Map.copyOf(context))
                .build();
        var textOnly = ChatClientResponse.builder()
                .chatResponse(textResponse("done"))
                .context(Map.copyOf(context))
                .build();

        var request1 = ChatClientRequest.builder().prompt(new Prompt("q")).context(context).build();
        var request2 = ChatClientRequest.builder().prompt(new Prompt("q2")).context(context).build();

        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request1)).thenReturn(toolResponse);
        when(chain.nextCall(request2)).thenReturn(textOnly);

        advisor.adviseCall(request1, chain);
        advisor.adviseCall(request2, chain);
        bridge.complete();

        var events = sink.asFlux().collectList().block();
        assertThat(events).isNotNull();
        assertThat(events).hasSize(2);
        assertThat(events.get(0).phase()).isEqualTo(ToolStreamEvent.PHASE_STARTED);
        assertThat(events.get(0).name()).isEqualTo("getAccountsByClient");
        assertThat(events.get(1).phase()).isEqualTo(ToolStreamEvent.PHASE_FINISHED);
        assertThat(events.get(1).name()).isEqualTo("getAccountsByClient");
        assertThat(events.get(1).durationMs()).isNotNull().isGreaterThanOrEqualTo(0L);
    }

    @Test
    void adviseCallSkipsEventsWhenAwaitingConfirmationMetadataPresent() {
        var advisor = new ToolIterationLoggingAdvisor(CREATE_PROPOSAL_POLICY);
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{}");
        var pendingResponse = ChatClientResponse.builder()
                .chatResponse(ChatResponse.builder()
                        .generations(List.of(new Generation(AssistantMessage.builder()
                                .content("")
                                .toolCalls(List.of(toolCall))
                                .build())))
                        .metadata(org.springframework.ai.chat.metadata.ChatResponseMetadata.builder()
                                .metadata(Map.of(ToolCallDecisions.AWAITING_DECISION_METADATA_KEY, List.of("call_1")))
                                .build())
                        .build())
                .context(Map.copyOf(context))
                .build();

        var request = ChatClientRequest.builder().prompt(new Prompt("create")).context(context).build();
        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request)).thenReturn(pendingResponse);

        advisor.adviseCall(request, chain);
        bridge.complete();

        assertThat(sink.asFlux().collectList().block()).isEmpty();
    }

    @Test
    void adviseCallSkipsCreateProposalWithoutAwaitingMetadataUsingConfirmationPolicy() {
        var advisor = new ToolIterationLoggingAdvisor(CREATE_PROPOSAL_POLICY);
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{}");
        var response = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(toolCall)))
                .context(Map.copyOf(context))
                .build();
        var request = ChatClientRequest.builder().prompt(new Prompt("create")).context(context).build();
        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request)).thenReturn(response);

        advisor.adviseCall(request, chain);
        bridge.complete();

        assertThat(sink.asFlux().collectList().block()).isEmpty();
    }

    @Test
    void adviseCallSkipsEntireBatchWhenAnyToolRequiresConfirmation() {
        var advisor = new ToolIterationLoggingAdvisor(CREATE_PROPOSAL_POLICY);
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var readOnly = new AssistantMessage.ToolCall("call_1", "function", "getAccountsByClient", "{}");
        var write = new AssistantMessage.ToolCall("call_2", "function", "createProposal", "{}");
        var response = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(readOnly, write)))
                .context(Map.copyOf(context))
                .build();
        var request = ChatClientRequest.builder().prompt(new Prompt("mixed")).context(context).build();
        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request)).thenReturn(response);

        advisor.adviseCall(request, chain);
        bridge.complete();

        assertThat(sink.asFlux().collectList().block()).isEmpty();
    }

    @Test
    void adviseStreamCollectsMultiChunkParallelToolCalls() {
        var advisor = new ToolIterationLoggingAdvisor();
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var first = new AssistantMessage.ToolCall("call_1", "function", "getAccountsByClient", "{}");
        var second = new AssistantMessage.ToolCall("call_2", "function", "getRisksByClient", "{}");
        var chunk1 = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(first)))
                .context(Map.copyOf(context))
                .build();
        var chunk2 = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(first, second)))
                .context(Map.copyOf(context))
                .build();

        var request = ChatClientRequest.builder().prompt(new Prompt("parallel")).context(context).build();
        var chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(request)).thenReturn(Flux.just(chunk1, chunk2));

        advisor.adviseStream(request, chain).collectList().block();
        bridge.onIterationStart();
        bridge.complete();

        var events = sink.asFlux().collectList().block();
        assertThat(events).extracting(ToolStreamEvent::phase)
                .containsExactly(
                        ToolStreamEvent.PHASE_STARTED,
                        ToolStreamEvent.PHASE_STARTED,
                        ToolStreamEvent.PHASE_FINISHED,
                        ToolStreamEvent.PHASE_FINISHED
                );
        assertThat(events).extracting(ToolStreamEvent::name)
                .containsExactly(
                        "getAccountsByClient",
                        "getRisksByClient",
                        "getAccountsByClient",
                        "getRisksByClient"
                );
    }

    @Test
    void adviseStreamSkipsCreateProposalGatedByPolicy() {
        var advisor = new ToolIterationLoggingAdvisor(CREATE_PROPOSAL_POLICY);
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        var context = new HashMap<String, Object>();
        context.put(ToolIterationLoggingAdvisor.TOOL_EVENT_BRIDGE_KEY, bridge);

        var toolCall = new AssistantMessage.ToolCall("call_1", "function", "createProposal", "{}");
        var chunk = ChatClientResponse.builder()
                .chatResponse(toolCallResponse(List.of(toolCall)))
                .context(Map.copyOf(context))
                .build();
        var request = ChatClientRequest.builder().prompt(new Prompt("create")).context(context).build();
        var chain = mock(StreamAdvisorChain.class);
        when(chain.nextStream(request)).thenReturn(Flux.just(chunk));

        advisor.adviseStream(request, chain).collectList().block();
        bridge.complete();

        assertThat(sink.asFlux().collectList().block()).isEmpty();
    }

    @Test
    void completeAbruptlyDoesNotEmitFinished() {
        Sinks.Many<ToolStreamEvent> sink = Sinks.many().unicast().onBackpressureBuffer();
        var bridge = new ToolEventBridge(sink);
        bridge.startTools(List.of("getAccountsByClient"));
        bridge.completeAbruptly();

        var events = sink.asFlux().collectList().block();
        assertThat(events).hasSize(1);
        assertThat(events.getFirst().phase()).isEqualTo(ToolStreamEvent.PHASE_STARTED);
    }

    private static ChatResponse textResponse(String text) {
        return ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage(text))))
                .build();
    }

    private static ChatResponse toolCallResponse(List<AssistantMessage.ToolCall> toolCalls) {
        return ChatResponse.builder()
                .generations(List.of(new Generation(AssistantMessage.builder()
                        .content("")
                        .toolCalls(toolCalls)
                        .build())))
                .build();
    }
}
