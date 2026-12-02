package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record PendingToolCallResponse(
        String key,
        String name,
        @Nullable String arguments,
        boolean requiresConfirmation
) {
}
