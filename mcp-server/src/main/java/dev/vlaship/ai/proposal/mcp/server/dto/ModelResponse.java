package dev.vlaship.ai.proposal.mcp.server.dto;

import java.util.List;

public record ModelResponse(String id, List<SecurityResponse> securities) {
}
