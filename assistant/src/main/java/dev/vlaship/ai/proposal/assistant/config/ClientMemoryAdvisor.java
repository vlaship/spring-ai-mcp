package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import dev.vlaship.ai.proposal.assistant.service.AdvisorMemoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Injects recent long-term advisor/client memory facts into the prompt.
 * Order: after {@code SafeGuardAdvisor}, before Modular RAG.
 */
@Slf4j
@RequiredArgsConstructor
public class ClientMemoryAdvisor implements CallAdvisor, StreamAdvisor {

    public static final String USER_ID_KEY = "advisorMemoryUserId";
    public static final String CLIENT_ID_KEY = "advisorMemoryClientId";
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 50;

    private final AdvisorMemoryService advisorMemoryService;

    @Override
    public String getName() {
        return ClientMemoryAdvisor.class.getSimpleName();
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        return chain.nextCall(augment(request));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return chain.nextStream(augment(request));
    }

    private ChatClientRequest augment(ChatClientRequest request) {
        var userId = resolveUserId(request);
        if (userId == null) {
            return request;
        }

        var clientId = resolveClientId(request);
        try {
            var memories = advisorMemoryService.findRecent(
                    userId, clientId, AdvisorMemoryService.DEFAULT_INJECT_LIMIT);
            var block = advisorMemoryService.formatForPrompt(memories);
            if (StringUtils.isBlank(block)) {
                return request;
            }

            var suffix = AssistantConstants.MEMORY_SYSTEM_HINT + "\n" + block;
            var prompt = request.prompt().augmentSystemMessage(system ->
                    system.mutate()
                            .text(StringUtils.defaultString(system.getText()) + "\n\n" + suffix)
                            .build());
            return request.mutate().prompt(prompt).build();
        } catch (RuntimeException ex) {
            log.warn("Failed to inject advisor memory for userId={}", userId, ex);
            return request;
        }
    }

    private static @Nullable UUID resolveUserId(ChatClientRequest request) {
        var raw = request.context().get(USER_ID_KEY);
        if (raw instanceof UUID uuid) {
            return uuid;
        }
        if (raw instanceof String text && StringUtils.isNotBlank(text)) {
            try {
                return UUID.fromString(text.trim());
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private static @Nullable String resolveClientId(ChatClientRequest request) {
        var raw = request.context().get(CLIENT_ID_KEY);
        if (raw == null) {
            return null;
        }
        return StringUtils.trimToNull(String.valueOf(raw));
    }
}
