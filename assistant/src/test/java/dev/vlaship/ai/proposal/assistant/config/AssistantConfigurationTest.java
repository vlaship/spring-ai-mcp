package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.boot.env.YamlPropertySourceLoader;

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
    void isConfirmationToolMatchesConfiguredWriteTools() {
        var tools = List.of("createProposal", "updateProposal");
        assertThat(AssistantConfiguration.isConfirmationTool("createProposal", tools)).isTrue();
        assertThat(AssistantConfiguration.isConfirmationTool("alt_1_updateProposal", tools)).isTrue();
        assertThat(AssistantConfiguration.isConfirmationTool("validateProposal", tools)).isFalse();
    }

    @Test
    void bindConfirmationToolsLoadsYamlList() throws IOException {
        var environment = new StandardEnvironment();
        var resource = new ClassPathResource("application.yml");
        var sources = new YamlPropertySourceLoader().load("application", resource);
        sources.forEach(source -> environment.getPropertySources().addFirst(source));

        var tools = AssistantConfiguration.bindConfirmationTools(environment);

        assertThat(tools).containsExactly("createProposal", "updateProposal");
    }

    @Test
    void bindConfirmationToolsFallsBackWhenMissing() {
        var tools = AssistantConfiguration.bindConfirmationTools(new MockEnvironment());
        assertThat(tools).containsExactly("createProposal");
    }

    @Test
    void readOnlyToolCallbackProviderExcludesConfirmationToolsLazily() {
        var readOnly = tool("getClientsByFaId");
        var create = tool("createProposal");
        var update = tool("alt_1_updateProposal");
        var validate = tool("validateProposal");

        when(provider.getToolCallbacks()).thenReturn(new ToolCallback[] { readOnly, create, update, validate });

        var filtered = AssistantConfiguration
                .readOnlyToolCallbackProvider(provider, List.of("createProposal", "updateProposal"))
                .getToolCallbacks();

        assertThat(filtered).containsExactly(readOnly, validate);
    }

    @Test
    void safeGuardAdvisorBlocksSensitiveWordsAndRunsFirst() {
        var advisor = new AssistantConfiguration().safeGuardAdvisor();
        assertThat(advisor.getOrder()).isEqualTo(org.springframework.core.Ordered.HIGHEST_PRECEDENCE);

        for (var word : AssistantConfiguration.SAFE_GUARD_SENSITIVE_WORDS) {
            assertThat(AssistantConstants.ASSISTANT_SYSTEM_PROMPT.toLowerCase())
                    .doesNotContain(word.toLowerCase());
        }
    }

    @Test
    void questionAnswerPromptWrapsContextInDataTagsAndSurvivesDollarQuery() {
        var rendered = AssistantConfiguration.questionAnswerPromptTemplate()
                .render(Map.of(
                        "query", "Draft a $50,000 proposal",
                        "question_answer_context", "risk guideline text"
                ));

        assertThat(rendered).contains("Draft a $50,000 proposal");
        assertThat(rendered).contains("<data>");
        assertThat(rendered).contains("risk guideline text");
        assertThat(rendered).contains("</data>");
    }

    private static ToolCallback tool(String name) {
        var callback = mock(ToolCallback.class);
        var definition = mock(ToolDefinition.class);
        when(definition.name()).thenReturn(name);
        when(callback.getToolDefinition()).thenReturn(definition);
        return callback;
    }
}
