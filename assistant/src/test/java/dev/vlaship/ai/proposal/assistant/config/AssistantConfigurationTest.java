package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssistantConfigurationTest {

    @Mock
    private SyncMcpToolCallbackProvider provider;

    @Test
    void isCreateProposalToolMatchesExactAndPrefixedNames() {
        assertThat(AssistantConfiguration.isCreateProposalTool("createProposal")).isTrue();
        assertThat(AssistantConfiguration.isCreateProposalTool("alt_1_createProposal")).isTrue();
        assertThat(AssistantConfiguration.isCreateProposalTool("getClientsByFaId")).isFalse();
    }

    @Test
    void readOnlyToolCallbackProviderExcludesCreateProposalVariantsLazily() {
        var readOnly = tool("getClientsByFaId");
        var create = tool("createProposal");
        var prefixed = tool("alt_1_createProposal");

        when(provider.getToolCallbacks()).thenReturn(new ToolCallback[] { readOnly, create, prefixed });

        var filtered = AssistantConfiguration.readOnlyToolCallbackProvider(provider).getToolCallbacks();

        assertThat(filtered).containsExactly(readOnly);
    }

    private static ToolCallback tool(String name) {
        var callback = mock(ToolCallback.class);
        var definition = mock(ToolDefinition.class);
        when(definition.name()).thenReturn(name);
        when(callback.getToolDefinition()).thenReturn(definition);
        return callback;
    }
}
