package dev.vlaship.ai.proposal.assistant.dto;

import jakarta.validation.constraints.NotBlank;

public record ProposalDraftRequest(
        @NotBlank String note
) {
}
