package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record ProposalRationaleResponse(
        String rationale,
        String evaluationStatus,
        @Nullable String feedback,
        boolean revised
) {
}
