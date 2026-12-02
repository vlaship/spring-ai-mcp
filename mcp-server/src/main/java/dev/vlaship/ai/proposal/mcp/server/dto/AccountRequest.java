package dev.vlaship.ai.proposal.mcp.server.dto;

import jakarta.validation.constraints.NotBlank;

public record AccountRequest(
        @NotBlank String id,
        @NotBlank String status
) {
}
