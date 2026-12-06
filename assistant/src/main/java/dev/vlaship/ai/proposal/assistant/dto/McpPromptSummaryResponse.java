package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record McpPromptSummaryResponse(
        String name,
        @Nullable String description,
        List<McpPromptArgumentResponse> arguments
) {
}
