package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.annotation.provider.complete.SyncMcpCompleteProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpCompletionsUnitTest {

    @Mock
    private ProposalService proposalService;

    private McpCompletions completions;

    @BeforeEach
    void setUp() {
        completions = new McpCompletions(proposalService);
    }

    @Test
    void completeModelIdFiltersByPrefix() {
        when(proposalService.listModelIds()).thenReturn(List.of("R1-M1", "R2-M1", "R2-M2"));

        assertThat(completions.completeModelId("R2")).containsExactly("R2-M1", "R2-M2");
    }

    @Test
    void promptCompletionsCoverKnownArgumentsAndIgnoreUnknown() {
        assertThat(completions.completeListAllClients("fa0")).containsExactly("FA01", "FA02");
        assertThat(completions.completeGetClientAccounts(
                new McpSchema.CompleteRequest.CompleteArgument("clientName", "cli")))
                .containsExactly("Client One", "Client Two");
        assertThat(completions.completeCreateInvestmentProposal(
                new McpSchema.CompleteRequest.CompleteArgument("investmentAmount", "5")))
                .containsExactly("50000");
        assertThat(completions.completeAnalyzeClientRisk(
                new McpSchema.CompleteRequest.CompleteArgument("unknown", "x")))
                .isEmpty();
    }

    @Test
    void syncCompleteProviderRegistersAnnotatedCompletions() {
        var provider = new SyncMcpCompleteProvider(List.of(completions));

        assertThat(provider.getCompleteSpecifications()).isNotEmpty();
    }
}
