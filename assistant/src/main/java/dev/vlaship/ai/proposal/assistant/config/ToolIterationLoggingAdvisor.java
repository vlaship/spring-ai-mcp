package dev.vlaship.ai.proposal.assistant.config;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.model.tool.ToolCallConfirmationPolicy;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.tool.metadata.ToolMetadata;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Observes every Tool Calling loop iteration (order inside {@link ToolCallingAdvisor}).
 * When a {@link ToolEventBridge} is present in the request context, emits live tool progress
 * events for the NDJSON stream side-channel.
 */
@Slf4j
public class ToolIterationLoggingAdvisor implements CallAdvisor, StreamAdvisor {

    public static final int ORDER = ToolCallingAdvisor.DEFAULT_ORDER + 100;

    public static final String TOOL_EVENT_BRIDGE_KEY = "toolEventBridge";

    private final ToolCallConfirmationPolicy confirmationPolicy;

    public ToolIterationLoggingAdvisor() {
        this(ToolCallConfirmationPolicy.none());
    }

    public ToolIterationLoggingAdvisor(ToolCallConfirmationPolicy confirmationPolicy) {
        this.confirmationPolicy = confirmationPolicy != null
                ? confirmationPolicy
                : ToolCallConfirmationPolicy.none();
    }

    @Override
    public String getName() {
        return ToolIterationLoggingAdvisor.class.getSimpleName();
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        var bridge = bridge(request);
        if (bridge != null) {
            bridge.onIterationStart();
        }
        var response = chain.nextCall(request);
        if (bridge != null) {
            emitStartedIfExecutable(bridge, response.chatResponse());
        } else {
            logIteration(response.chatResponse());
        }
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        var bridge = bridge(request);
        if (bridge != null) {
            bridge.onIterationStart();
        }
        // Collect tool calls across chunks; emit started only after the iteration stream
        // completes (before ToolCallingAdvisor executes tools / confirmation).
        Map<String, AssistantMessage.ToolCall> collected = new LinkedHashMap<>();
        return chain.nextStream(request)
                .doOnNext(response -> {
                    logIteration(response.chatResponse());
                    collectToolCalls(collected, response.chatResponse());
                })
                .doOnComplete(() -> {
                    if (bridge == null) {
                        return;
                    }
                    emitStartedForCollected(bridge, List.copyOf(collected.values()), null);
                });
    }

    private void emitStartedIfExecutable(@Nullable ToolEventBridge bridge, @Nullable ChatResponse chatResponse) {
        logIteration(chatResponse);
        if (bridge == null || chatResponse == null || !chatResponse.hasToolCalls()) {
            return;
        }
        if (!ToolCallDecisions.awaitingDecision(chatResponse).isEmpty()) {
            return;
        }
        var toolCalls = toolCallsOf(chatResponse);
        emitStartedForCollected(bridge, toolCalls, chatResponse);
    }

    private void emitStartedForCollected(
            ToolEventBridge bridge,
            List<AssistantMessage.ToolCall> toolCalls,
            @Nullable ChatResponse chatResponse
    ) {
        if (toolCalls.isEmpty()) {
            return;
        }
        if (chatResponse != null && !ToolCallDecisions.awaitingDecision(chatResponse).isEmpty()) {
            return;
        }
        if (requiresConfirmation(toolCalls)) {
            return;
        }
        var names = new ArrayList<String>(toolCalls.size());
        for (var toolCall : toolCalls) {
            if (toolCall.name() != null && !toolCall.name().isBlank()) {
                names.add(toolCall.name());
            }
        }
        if (!names.isEmpty()) {
            bridge.startTools(names);
        }
    }

    private boolean requiresConfirmation(List<AssistantMessage.ToolCall> toolCalls) {
        var metadata = ToolMetadata.builder().build();
        for (var toolCall : toolCalls) {
            if (confirmationPolicy.requiresConfirmation(toolCall, metadata)) {
                return true;
            }
        }
        return false;
    }

    private static void collectToolCalls(
            Map<String, AssistantMessage.ToolCall> collected,
            @Nullable ChatResponse chatResponse
    ) {
        for (var toolCall : toolCallsOf(chatResponse)) {
            var key = toolCallKey(toolCall, collected.size());
            collected.put(key, toolCall);
        }
    }

    private static List<AssistantMessage.ToolCall> toolCallsOf(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null || chatResponse.getResult().getOutput() == null) {
            return List.of();
        }
        var toolCalls = chatResponse.getResult().getOutput().getToolCalls();
        return toolCalls == null ? List.of() : toolCalls;
    }

    private static String toolCallKey(AssistantMessage.ToolCall toolCall, int fallbackIndex) {
        if (toolCall.id() != null && !toolCall.id().isBlank()) {
            return toolCall.id();
        }
        return "idx-" + fallbackIndex + "-" + toolCall.name();
    }

    private void logIteration(@Nullable ChatResponse chatResponse) {
        if (chatResponse == null) {
            return;
        }
        log.debug("Tool-loop iteration: hasToolCalls={}", chatResponse.hasToolCalls());
    }

    @Nullable
    private static ToolEventBridge bridge(ChatClientRequest request) {
        var value = request.context().get(TOOL_EVENT_BRIDGE_KEY);
        return value instanceof ToolEventBridge toolEventBridge ? toolEventBridge : null;
    }
}
