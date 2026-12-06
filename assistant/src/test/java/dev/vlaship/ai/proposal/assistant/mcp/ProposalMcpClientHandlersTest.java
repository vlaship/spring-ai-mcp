package dev.vlaship.ai.proposal.assistant.mcp;

import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProposalMcpClientHandlersTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient.Builder chatClientBuilder;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient samplingChatClient;

    private ProposalMcpClientHandlers handlers;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.defaultSystem(anyString()).build()).thenReturn(samplingChatClient);
        handlers = new ProposalMcpClientHandlers(chatClientBuilder);
    }

    @Test
    void elicitationAcceptsDefaultCurrencyAndHorizon() {
        var schema = Map.<String, Object>of(
                "type", "object",
                "properties", Map.of(
                        "currency", Map.of("type", "string"),
                        "horizonYears", Map.of("type", "integer")
                )
        );
        var request = McpSchema.ElicitFormRequest.builder("Need preferences", schema).build();

        var result = handlers.handleElicitation(request);

        assertThat(result.action()).isEqualTo(McpSchema.ElicitResult.Action.ACCEPT);
        assertThat(result.content()).containsEntry("currency", "USD");
        assertThat(result.content()).containsEntry("horizonYears", 5);
    }

    @Test
    void elicitationReturnsOnlySchemaRequestedProperties() {
        var schema = Map.<String, Object>of(
                "type", "object",
                "properties", Map.of("currency", Map.of("type", "string"))
        );
        var request = McpSchema.ElicitFormRequest.builder("Need currency only", schema).build();

        var result = handlers.handleElicitation(request);

        assertThat(result.content()).containsEntry("currency", "USD");
        assertThat(result.content()).doesNotContainKey("horizonYears");
    }

    @Test
    void elicitationFallsBackWhenSchemaPropertiesAbsent() {
        var schema = Map.<String, Object>of("type", "object");
        var request = McpSchema.ElicitFormRequest.builder("Need preferences", schema).build();

        var result = handlers.handleElicitation(request);

        assertThat(result.content()).containsEntry("currency", "USD");
        assertThat(result.content()).containsEntry("horizonYears", 5);
    }

    @Test
    void samplingReturnsAssistantMessage() {
        when(samplingChatClient.prompt().system(anyString()).user(anyString()).call().content())
                .thenReturn("A balanced moderate proposal for Client One.");

        var request = McpSchema.CreateMessageRequest.builder()
                .messages(List.of(new McpSchema.SamplingMessage(
                        McpSchema.Role.USER,
                        new McpSchema.TextContent("Outline: FA01 Client One moderate 50000")
                )))
                .maxTokens(256)
                .build();

        var result = handlers.handleSampling(request);

        assertThat(result.role()).isEqualTo(McpSchema.Role.ASSISTANT);
        assertThat(result.content()).isInstanceOf(McpSchema.TextContent.class);
        assertThat(((McpSchema.TextContent) result.content()).text())
                .contains("balanced moderate proposal");
        assertThat(result.model()).isEqualTo("proposal-assistant");
    }

    @Test
    void samplingFallsBackWhenChatClientThrows() {
        when(samplingChatClient.prompt().system(anyString()).user(anyString()).call().content())
                .thenThrow(new RuntimeException("model unavailable"));

        var request = McpSchema.CreateMessageRequest.builder()
                .messages(List.of(new McpSchema.SamplingMessage(
                        McpSchema.Role.USER,
                        new McpSchema.TextContent("Outline")
                )))
                .maxTokens(256)
                .build();

        var result = handlers.handleSampling(request);

        assertThat(((McpSchema.TextContent) result.content()).text())
                .contains("Unable to draft a sampled summary");
    }
}
