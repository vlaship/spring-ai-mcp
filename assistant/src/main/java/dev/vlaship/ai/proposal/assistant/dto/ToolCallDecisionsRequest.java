package dev.vlaship.ai.proposal.assistant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ToolCallDecisionsRequest(
        @NotNull UUID chatId,
        @NotEmpty @Valid List<ToolCallDecisionRequest> decisions
) {
}
