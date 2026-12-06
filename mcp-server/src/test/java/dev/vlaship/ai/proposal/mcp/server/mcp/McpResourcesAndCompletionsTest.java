package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.support.PostgresTestcontainers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIf("dev.vlaship.ai.proposal.mcp.server.support.PostgresTestcontainers#dockerAvailable")
@SpringBootTest
class McpResourcesAndCompletionsTest extends PostgresTestcontainers {

    @Autowired
    private McpResources mcpResources;

    @Autowired
    private McpCompletions mcpCompletions;

    @Autowired
    private McpProtocolTools mcpProtocolTools;

    @Test
    void modelFactSheetAndSuitabilityResourceAreAvailable() {
        var sheet = mcpResources.modelFactSheet("R2-M1");
        assertThat(sheet).contains("R2-M1").contains("Risk id:");

        var unknown = mcpResources.modelFactSheet("NO-SUCH");
        assertThat(unknown).contains("Unknown model id");

        assertThat(mcpResources.suitabilityGuidelines()).contains("validateProposal");
    }

    @Test
    void completionsFilterByPrefix() {
        assertThat(mcpCompletions.completeModelId("R2")).allMatch(id -> id.startsWith("R2"));
        assertThat(mcpCompletions.completeListAllClients("fa0")).containsExactly("FA01", "FA02");
    }

    @Test
    void protocolToolsFailSoftWithoutSamplingContext() {
        var context = org.mockito.Mockito.mock(
                org.springframework.ai.mcp.annotation.context.McpSyncRequestContext.class);
        org.mockito.Mockito.when(context.sampleEnabled()).thenReturn(false);
        org.mockito.Mockito.when(context.elicitEnabled()).thenReturn(false);

        var preferences = mcpProtocolTools.collectInvestmentPreferences(context, null, null);
        assertThat(preferences.success()).isTrue();
        assertThat(preferences.data().currency()).isEqualTo("USD");
        assertThat(preferences.data().horizonYears()).isEqualTo(5);

        var summary = mcpProtocolTools.generateProposalSummary(context, "Moderate 50k for Client One");
        assertThat(summary.success()).isFalse();
        assertThat(summary.error().code()).isEqualTo("SAMPLING_UNAVAILABLE");
    }
}
