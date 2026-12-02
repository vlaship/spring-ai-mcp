package dev.vlaship.ai.proposal.assistant.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.model.ChatResponse;
import reactor.core.publisher.Flux;

/**
 * Observes every Tool Calling loop iteration (order inside {@link ToolCallingAdvisor}).
 */
@Slf4j
public class ToolIterationLoggingAdvisor implements CallAdvisor, StreamAdvisor {

    public static final int ORDER = ToolCallingAdvisor.DEFAULT_ORDER + 100;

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
        var response = chain.nextCall(request);
        logIteration(response.chatResponse());
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return chain.nextStream(request).doOnNext(response -> logIteration(response.chatResponse()));
    }

    private void logIteration(ChatResponse chatResponse) {
        if (chatResponse == null) {
            return;
        }
        log.debug("Tool-loop iteration: hasToolCalls={}", chatResponse.hasToolCalls());
    }
}
