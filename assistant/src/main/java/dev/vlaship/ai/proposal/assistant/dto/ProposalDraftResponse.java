package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record ProposalDraftResponse(
        @Nullable String faId,
        @Nullable String clientId,
        @Nullable String clientName,
        @Nullable List<String> accountIds,
        @Nullable String riskId,
        @Nullable String riskName,
        @Nullable String modelId,
        @Nullable String currency,
        @Nullable Double amount,
        @Nullable String rationale
) {
}
