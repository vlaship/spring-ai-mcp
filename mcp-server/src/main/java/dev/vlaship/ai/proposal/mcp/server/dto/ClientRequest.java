package dev.vlaship.ai.proposal.mcp.server.dto;

import jakarta.validation.constraints.NotBlank;

public record ClientRequest(
        @NotBlank String id,
        @NotBlank String name
) {
}
