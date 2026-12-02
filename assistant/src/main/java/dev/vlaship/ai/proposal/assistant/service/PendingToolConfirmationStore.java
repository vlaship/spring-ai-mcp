package dev.vlaship.ai.proposal.assistant.service;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds paused tool-calling replies until the advisor confirms or denies them.
 * Do not accept a ChatResponse from the client — only values stored here.
 */
@Component
public class PendingToolConfirmationStore {

    private final Map<UUID, PendingConfirmation> byChatId = new ConcurrentHashMap<>();

    public void put(UUID userId, UUID chatId, ChatResponse reply) {
        byChatId.put(chatId, new PendingConfirmation(userId, chatId, reply));
    }

    public Optional<PendingConfirmation> find(UUID userId, UUID chatId) {
        var pending = byChatId.get(chatId);
        if (pending == null || !pending.userId().equals(userId)) {
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    public void remove(UUID chatId) {
        byChatId.remove(chatId);
    }

    public record PendingConfirmation(UUID userId, UUID chatId, ChatResponse reply) {
    }
}
