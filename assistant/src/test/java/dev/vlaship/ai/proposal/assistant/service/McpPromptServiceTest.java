package dev.vlaship.ai.proposal.assistant.service;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration.CloseableMcpSyncClients;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpPromptServiceTest {

    @Mock
    private McpSyncClient mcpSyncClient;

    private McpPromptService service;

    @BeforeEach
    void setUp() {
        service = new McpPromptService(new CloseableMcpSyncClients(List.of(mcpSyncClient)));
    }

    @Test
    void listPromptsMapsNameDescriptionAndArguments() {
        when(mcpSyncClient.listPrompts()).thenReturn(new McpSchema.ListPromptsResult(
                List.of(new McpSchema.Prompt(
                        "list-all-clients",
                        "List clients",
                        List.of(new McpSchema.PromptArgument("faId", "FA id", true))
                )),
                null
        ));

        var prompts = service.listPrompts();

        assertThat(prompts).hasSize(1);
        assertThat(prompts.getFirst().name()).isEqualTo("list-all-clients");
        assertThat(prompts.getFirst().description()).isEqualTo("List clients");
        assertThat(prompts.getFirst().arguments()).hasSize(1);
        assertThat(prompts.getFirst().arguments().getFirst().name()).isEqualTo("faId");
        assertThat(prompts.getFirst().arguments().getFirst().required()).isTrue();
    }

    @Test
    void renderPromptReturnsMessageText() {
        when(mcpSyncClient.getPrompt(any())).thenReturn(new McpSchema.GetPromptResult(
                "List clients prompt",
                List.of(new McpSchema.PromptMessage(
                        McpSchema.Role.USER,
                        new McpSchema.TextContent("Get all clients for Financial Advisor ID: FA01")
                ))
        ));

        var rendered = service.renderPrompt("list-all-clients", Map.of("faId", "FA01"));

        assertThat(rendered.name()).isEqualTo("list-all-clients");
        assertThat(rendered.description()).isEqualTo("List clients prompt");
        assertThat(rendered.messages()).containsExactly(
                "Get all clients for Financial Advisor ID: FA01"
        );
    }

    @Test
    void renderPromptRejectsBlankName() {
        assertThatThrownBy(() -> service.renderPrompt("  ", Map.of()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Prompt name must not be blank");
    }

    @Test
    void renderPromptMapsUnknownPromptMcpErrorToNotFound() {
        when(mcpSyncClient.getPrompt(any())).thenThrow(McpError.RESOURCE_NOT_FOUND.apply("prompt://missing"));

        assertThatThrownBy(() -> service.renderPrompt("missing", Map.of()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void renderPromptMapsInvalidParamsToBadRequest() {
        when(mcpSyncClient.getPrompt(any())).thenThrow(
                McpError.builder(-32602).message("Invalid params").build()
        );

        assertThatThrownBy(() -> service.renderPrompt("list-all-clients", Map.of()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void listPromptsMapsTransportFailuresToBadGateway() {
        when(mcpSyncClient.listPrompts()).thenThrow(new RuntimeException("connection reset"));

        assertThatThrownBy(() -> service.listPrompts())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
