package dev.vlaship.ai.proposal.assistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

public record ToolCallDecisionRequest(
        @NotBlank String key,
        @NotNull Boolean allow,
        @Nullable String message
) {
}
