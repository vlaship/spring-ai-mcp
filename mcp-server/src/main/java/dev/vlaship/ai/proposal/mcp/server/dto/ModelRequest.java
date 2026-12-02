package dev.vlaship.ai.proposal.mcp.server.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ModelRequest(
        @NotBlank String id, @Size(min = 1) List<@Valid SecurityRequest> securities
) {
}
