package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record McpPromptArgumentResponse(
        String name,
        @Nullable String description,
        boolean required
) {
}
