package dev.vlaship.ai.proposal.mcp.server.dto;

import java.util.List;

public record ProposalValidationResponse(
        boolean valid,
        List<String> errors,
        List<String> warnings
) {
}
