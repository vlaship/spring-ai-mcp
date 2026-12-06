package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record EvaluationResult(
        @Nullable String status,
        @Nullable String feedback
) {
    public static final String PASS = "PASS";
    public static final String NEEDS_REVISION = "NEEDS_REVISION";
}
