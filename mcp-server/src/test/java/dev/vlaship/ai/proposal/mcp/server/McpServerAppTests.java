package dev.vlaship.ai.proposal.mcp.server;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.AmountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import dev.vlaship.ai.proposal.mcp.server.mcp.McpPrompts;
import dev.vlaship.ai.proposal.mcp.server.mcp.McpTools;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class McpServerAppTests {

    @Autowired
    private McpTools mcpTools;

    @Autowired
    private McpPrompts mcpPrompts;

    @Test
    void contextLoadsAndRegistersMcpBeans() {
        assertThat(mcpTools).isNotNull();
        assertThat(mcpPrompts).isNotNull();
    }

    @Test
    void getClientsByFaIdReturnsClientsForValidId() {
        var clients = mcpTools.getClientsByFaId("FA01");

        assertThat(clients).hasSize(2);
        assertThat(clients.getFirst().id()).isEqualTo("C-FA01-1");
    }

    @Test
    void getClientsByFaIdRejectsInvalidLength() {
        assertThatThrownBy(() -> mcpTools.getClientsByFaId("FA1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("4 characters");
    }

    @Test
    void createProposalBuildsProposalResponse() {
        var request = new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                List.of(new AccountRequest("C-FA01-1-A1", "OPEN")),
                new RiskRequest("R2", "Moderate"),
                List.of(new SecurityRequest("S1", "AAPL", "037833100", "US0378331005")),
                new AmountRequest("USD", new BigDecimal("50000.00"))
        );

        var response = mcpTools.createProposal(request);

        assertThat(response.id()).startsWith("P-");
        assertThat(response.status()).isEqualTo("CREATED");
        assertThat(response.client().name()).isEqualTo("Client One");
    }

    @Test
    void promptsRenderExpectedArguments() {
        assertThat(mcpPrompts.getClientAccountsPrompt("FA01", null))
                .contains("FA01")
                .contains("first client");
        assertThat(mcpPrompts.createInvestmentProposalPrompt("FA01", "Client One", "50000"))
                .contains("FA01")
                .contains("Client One")
                .contains("$50000");
        assertThat(mcpPrompts.analyzeClientRiskPrompt("FA01", "Client One"))
                .contains("FA01")
                .contains("Client One");
        assertThat(mcpPrompts.listAllClientsPrompt("FA01"))
                .contains("FA01");
    }
}
