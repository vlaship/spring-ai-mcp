package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ToolIterationLoggingAdvisorTest {

    @Test
    void orderIsInsideToolCallingLoop() {
        var advisor = new ToolIterationLoggingAdvisor();
        assertThat(advisor.getOrder()).isGreaterThan(ToolCallingAdvisor.DEFAULT_ORDER);
        assertThat(advisor.getName()).isEqualTo("ToolIterationLoggingAdvisor");
    }

    @Test
    void adviseCallDelegatesToChain() {
        var advisor = new ToolIterationLoggingAdvisor();
        var request = ChatClientRequest.builder()
                .prompt(new Prompt("hello"))
                .context(Map.of())
                .build();
        var response = ChatClientResponse.builder()
                .chatResponse(ChatResponse.builder()
                        .generations(List.of(new Generation(new AssistantMessage("ok"))))
                        .build())
                .context(Map.of())
                .build();
        var chain = mock(CallAdvisorChain.class);
        when(chain.nextCall(request)).thenReturn(response);

        var result = advisor.adviseCall(request, chain);

        assertThat(result).isSameAs(response);
        verify(chain).nextCall(request);
    }
}
