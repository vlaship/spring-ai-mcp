package dev.vlaship.ai.proposal.mcp.server.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record McpToolResult<T>(
        boolean success,
        @Nullable T data,
        @Nullable McpToolError error
) {

    public static <T> McpToolResult<T> ok(T data) {
        return new McpToolResult<>(true, data, null);
    }

    public static <T> McpToolResult<T> fail(String code, String message, String hint) {
        return new McpToolResult<>(false, null, new McpToolError(code, message, hint));
    }
}
