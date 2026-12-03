package dev.vlaship.ai.proposal.mcp.server.dto;

public record McpToolError(
        String code,
        String message,
        String hint
) {
}
