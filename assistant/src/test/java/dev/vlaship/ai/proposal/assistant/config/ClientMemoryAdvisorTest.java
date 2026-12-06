package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.model.AdvisorMemory;
import dev.vlaship.ai.proposal.assistant.service.AdvisorMemoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientMemoryAdvisorTest {

    @Mock
    private AdvisorMemoryService advisorMemoryService;

    @Mock
    private CallAdvisorChain callChain;

    @Mock
    private StreamAdvisorChain streamChain;

    private ClientMemoryAdvisor advisor;

    @BeforeEach
    void setUp() {
        advisor = new ClientMemoryAdvisor(advisorMemoryService);
    }

    @Test
    void adviseCallAugmentsExistingSystemMessage() {
        var userId = UUID.randomUUID();
        when(advisorMemoryService.findRecent(eq(userId), eq("C1"), anyInt()))
                .thenReturn(List.of(new AdvisorMemory(
                        UUID.randomUUID(), userId, "C1", AdvisorMemory.KIND_DENY_REASON, "too aggressive", Instant.now())));
        when(advisorMemoryService.formatForPrompt(any()))
                .thenReturn("<memory>\n- [DENY_REASON] client=C1: too aggressive\n</memory>");

        var captured = new AtomicReference<ChatClientRequest>();
        when(callChain.nextCall(any())).thenAnswer(invocation -> {
            captured.set(invocation.getArgument(0));
            return ChatClientResponse.builder().build();
        });

        var request = ChatClientRequest.builder()
                .prompt(new Prompt(List.of(
                        new SystemMessage("Primary system prompt"),
                        new UserMessage("Hello"))))
                .context(Map.of(
                        ClientMemoryAdvisor.USER_ID_KEY, userId,
                        ClientMemoryAdvisor.CLIENT_ID_KEY, "C1"))
                .build();

        advisor.adviseCall(request, callChain);

        var prompt = captured.get().prompt();
        assertThat(prompt.getSystemMessages()).hasSize(1);
        assertThat(prompt.getSystemMessage().getText())
                .startsWith("Primary system prompt")
                .contains("<memory>")
                .contains("too aggressive");
        verify(advisorMemoryService).findRecent(userId, "C1", AdvisorMemoryService.DEFAULT_INJECT_LIMIT);
    }

    @Test
    void adviseCallNoOpsWithoutUserId() {
        when(callChain.nextCall(any())).thenReturn(ChatClientResponse.builder().build());

        var request = ChatClientRequest.builder()
                .prompt(new Prompt("Hello"))
                .context(Map.of())
                .build();

        advisor.adviseCall(request, callChain);

        verify(advisorMemoryService, never()).findRecent(any(), any(), anyInt());
        verify(callChain).nextCall(request);
    }

    @Test
    void adviseCallNoOpsWhenMemoryEmpty() {
        var userId = UUID.randomUUID();
        when(advisorMemoryService.findRecent(eq(userId), eq(null), anyInt())).thenReturn(List.of());
        when(advisorMemoryService.formatForPrompt(List.of())).thenReturn("");
        when(callChain.nextCall(any())).thenReturn(ChatClientResponse.builder().build());

        var request = ChatClientRequest.builder()
                .prompt(new Prompt(List.of(new SystemMessage("Primary"), new UserMessage("Hi"))))
                .context(Map.of(ClientMemoryAdvisor.USER_ID_KEY, userId))
                .build();

        advisor.adviseCall(request, callChain);

        verify(callChain).nextCall(request);
    }

    @Test
    void adviseStreamFailsSoftOnLookupError() {
        var userId = UUID.randomUUID();
        when(advisorMemoryService.findRecent(eq(userId), eq(null), anyInt()))
                .thenThrow(new RuntimeException("db down"));
        when(streamChain.nextStream(any())).thenReturn(Flux.empty());

        var request = ChatClientRequest.builder()
                .prompt(new Prompt(List.of(new SystemMessage("Primary"), new UserMessage("Hi"))))
                .context(Map.of(ClientMemoryAdvisor.USER_ID_KEY, userId))
                .build();

        advisor.adviseStream(request, streamChain).collectList().block();

        verify(streamChain).nextStream(request);
    }

    @Test
    void orderIsAfterSafeGuard() {
        assertThat(advisor.getOrder()).isGreaterThan(org.springframework.core.Ordered.HIGHEST_PRECEDENCE);
        assertThat(advisor.getOrder()).isEqualTo(ClientMemoryAdvisor.ORDER);
    }
}
