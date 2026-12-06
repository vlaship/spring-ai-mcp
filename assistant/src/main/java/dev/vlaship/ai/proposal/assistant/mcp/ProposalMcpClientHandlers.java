package dev.vlaship.ai.proposal.assistant.mcp;

import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.annotation.McpElicitation;
import org.springframework.ai.mcp.annotation.McpSampling;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class ProposalMcpClientHandlers {

    private static final String CLIENT = "proposal-mcp";
    private static final String DEFAULT_CURRENCY = "USD";
    private static final int DEFAULT_HORIZON_YEARS = 5;
    private static final String SAMPLING_SYSTEM = """
            You draft short client-friendly investment proposal summaries.
            Do not invent numbers. Keep the answer under 120 words.
            """;

    private final ChatClient samplingChatClient;

    public ProposalMcpClientHandlers(ChatClient.Builder chatClientBuilder) {
        this.samplingChatClient = chatClientBuilder
                .defaultSystem(SAMPLING_SYSTEM)
                .build();
    }

    @McpSampling(clients = CLIENT)
    public McpSchema.CreateMessageResult handleSampling(McpSchema.CreateMessageRequest request) {
        log.info("MCP sampling request from {}", CLIENT);
        var promptText = extractUserText(request);
        var system = request != null && request.systemPrompt() != null && !request.systemPrompt().isBlank()
                ? request.systemPrompt()
                : SAMPLING_SYSTEM;
        String content;
        try {
            content = samplingChatClient.prompt()
                    .system(system)
                    .user(promptText == null || promptText.isBlank() ? "Draft a short proposal summary." : promptText)
                    .call()
                    .content();
        } catch (RuntimeException ex) {
            log.warn("MCP sampling via ChatClient failed; using fallback text", ex);
            content = "Unable to draft a sampled summary right now. Please summarize the proposal in chat.";
        }
        if (content == null || content.isBlank()) {
            content = "No summary was generated.";
        }
        return McpSchema.CreateMessageResult.builder()
                .role(McpSchema.Role.ASSISTANT)
                .message(content.trim())
                .model("proposal-assistant")
                .build();
    }

    @McpElicitation(clients = CLIENT)
    public McpSchema.ElicitResult handleElicitation(McpSchema.ElicitRequest request) {
        log.info("MCP elicitation request from {}: {}", CLIENT, request == null ? null : request.message());
        Map<String, Object> content = new HashMap<>();

        if (request instanceof McpSchema.ElicitFormRequest formRequest
                && formRequest.requestedSchema() != null) {
            Object propertiesObj = formRequest.requestedSchema().get("properties");
            if (propertiesObj instanceof Map<?, ?> properties) {
                if (properties.containsKey("currency")) {
                    content.put("currency", DEFAULT_CURRENCY);
                }
                if (properties.containsKey("horizonYears")) {
                    content.put("horizonYears", DEFAULT_HORIZON_YEARS);
                }
            } else {
                content.put("currency", DEFAULT_CURRENCY);
                content.put("horizonYears", DEFAULT_HORIZON_YEARS);
            }
        } else {
            content.put("currency", DEFAULT_CURRENCY);
            content.put("horizonYears", DEFAULT_HORIZON_YEARS);
        }

        return new McpSchema.ElicitResult(McpSchema.ElicitResult.Action.ACCEPT, content);
    }

    private static String extractUserText(McpSchema.CreateMessageRequest request) {
        if (request == null || request.messages() == null || request.messages().isEmpty()) {
            return "";
        }
        var first = request.messages().getFirst();
        if (first == null || first.content() == null) {
            return "";
        }
        if (first.content() instanceof McpSchema.TextContent textContent) {
            return textContent.text() == null ? "" : textContent.text();
        }
        return first.content().toString();
    }
}
