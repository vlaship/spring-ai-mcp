package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.dto.McpPromptArgumentResponse;
import dev.vlaship.ai.proposal.assistant.dto.McpPromptRenderResponse;
import dev.vlaship.ai.proposal.assistant.dto.McpPromptSummaryResponse;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration.CloseableMcpSyncClients;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class McpPromptService {

    private static final int JSON_RPC_INVALID_PARAMS = -32602;
    private static final int MCP_RESOURCE_NOT_FOUND = -32002;

    private final List<McpSyncClient> clients;

    public McpPromptService(CloseableMcpSyncClients closeableMcpSyncClients) {
        this.clients = List.copyOf(closeableMcpSyncClients.clients());
    }

    public List<McpPromptSummaryResponse> listPrompts() {
        var client = requireClient();
        try {
            var result = client.listPrompts();
            if (result == null || result.prompts() == null) {
                return List.of();
            }
            return result.prompts().stream().map(this::toSummary).toList();
        } catch (McpError ex) {
            throw mapMcpError(ex, "Failed to list MCP prompts");
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "MCP prompt listing failed", ex);
        }
    }

    public McpPromptRenderResponse renderPrompt(String name, @Nullable Map<String, String> arguments) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Prompt name must not be blank");
        }
        var client = requireClient();
        Map<String, Object> args = new HashMap<>();
        if (arguments != null) {
            arguments.forEach((key, value) -> {
                if (key != null && !key.isBlank() && value != null) {
                    args.put(key, value);
                }
            });
        }
        try {
            var result = client.getPrompt(new McpSchema.GetPromptRequest(name.trim(), args));
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Prompt not found: " + name);
            }
            var messages = result.messages() == null
                    ? List.<String>of()
                    : result.messages().stream().map(this::messageText).filter(text -> !text.isBlank()).toList();
            return new McpPromptRenderResponse(name.trim(), result.description(), messages);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (McpError ex) {
            throw mapMcpError(ex, "Prompt not found: " + name);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "MCP prompt render failed", ex);
        }
    }

    private McpSyncClient requireClient() {
        if (clients.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No MCP client is configured");
        }
        return clients.getFirst();
    }

    private ResponseStatusException mapMcpError(McpError error, String notFoundFallback) {
        var rpc = error.getJsonRpcError();
        Integer code = rpc == null ? null : rpc.code();
        String message = rpc == null || rpc.message() == null || rpc.message().isBlank()
                ? error.getMessage()
                : rpc.message();
        if (message == null || message.isBlank()) {
            message = notFoundFallback;
        }
        if (code != null && code == MCP_RESOURCE_NOT_FOUND) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND, message, error);
        }
        if (code != null && code == JSON_RPC_INVALID_PARAMS) {
            return new ResponseStatusException(HttpStatus.BAD_REQUEST, message, error);
        }
        if (message.toLowerCase(Locale.ROOT).contains("not found")) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND, message, error);
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message, error);
    }

    private McpPromptSummaryResponse toSummary(McpSchema.Prompt prompt) {
        var args = prompt.arguments() == null
                ? List.<McpPromptArgumentResponse>of()
                : prompt.arguments().stream()
                        .map(arg -> new McpPromptArgumentResponse(
                                arg.name(),
                                arg.description(),
                                Boolean.TRUE.equals(arg.required())))
                        .toList();
        return new McpPromptSummaryResponse(prompt.name(), prompt.description(), args);
    }

    private String messageText(McpSchema.PromptMessage message) {
        if (message == null || message.content() == null) {
            return "";
        }
        if (message.content() instanceof McpSchema.TextContent textContent) {
            return textContent.text() == null ? "" : textContent.text();
        }
        return message.content().toString();
    }
}
