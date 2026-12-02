package dev.vlaship.ai.proposal.assistant.dto;

import dev.vlaship.ai.proposal.assistant.model.Chat;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ChatSummaryResponse(
        UUID chatId,
        @Nullable String title,
        Instant createdAt
) {

    public static ChatSummaryResponse from(Chat chat) {
        return new ChatSummaryResponse(
                Objects.requireNonNull(chat.chatId()),
                chat.title(),
                chat.createdAt()
        );
    }
}
