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
import org.springframework.core.env.Environment;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class McpServerAppTests {

    @Autowired
    private McpTools mcpTools;

    @Autowired
    private McpPrompts mcpPrompts;

    @Autowired
    private Environment environment;

    @Test
    void contextLoadsAndRegistersMcpBeans() {
        assertThat(mcpTools).isNotNull();
        assertThat(mcpPrompts).isNotNull();
        assertThat(environment.getProperty("spring.threads.virtual.enabled")).isEqualTo("true");
    }

    @Test
    void getClientsByFaIdReturnsClientsForValidId() {
        var result = mcpTools.getClientsByFaId("FA01");

        assertThat(result.success()).isTrue();
        assertThat(result.error()).isNull();
        assertThat(result.data()).hasSize(2);
        assertThat(result.data().getFirst().id()).isEqualTo("C-FA01-1");
    }

    @Test
    void getClientsByFaIdRejectsInvalidLength() {
        var result = mcpTools.getClientsByFaId("FA1");

        assertThat(result.success()).isFalse();
        assertThat(result.data()).isNull();
        assertThat(result.error()).isNotNull();
        assertThat(result.error().code()).isEqualTo("INVALID_FA_ID");
        assertThat(result.error().message()).contains("4");
        assertThat(result.error().hint()).isNotBlank();
    }

    @Test
    void getAccountsAndRisksRejectInvalidClient() {
        var accountsResult = mcpTools.getAccountsByClient(new ClientRequest("", "Client One"));
        var risksResult = mcpTools.getRisksByClient(null);

        assertThat(accountsResult.success()).isFalse();
        assertThat(accountsResult.data()).isNull();
        assertThat(accountsResult.error()).isNotNull();
        assertThat(accountsResult.error().code()).isEqualTo("INVALID_CLIENT");
        assertThat(accountsResult.error().hint()).isNotBlank();

        assertThat(risksResult.success()).isFalse();
        assertThat(risksResult.data()).isNull();
        assertThat(risksResult.error()).isNotNull();
        assertThat(risksResult.error().code()).isEqualTo("INVALID_CLIENT");
    }

    @Test
    void getModelsByRiskRejectsInvalidRisk() {
        var result = mcpTools.getModelsByRisk(new RiskRequest("R2", " "));

        assertThat(result.success()).isFalse();
        assertThat(result.data()).isNull();
        assertThat(result.error()).isNotNull();
        assertThat(result.error().code()).isEqualTo("INVALID_RISK");
        assertThat(result.error().hint()).isNotBlank();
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

        var result = mcpTools.createProposal(request);

        assertThat(result.success()).isTrue();
        assertThat(result.error()).isNull();
        assertThat(result.data()).isNotNull();
        assertThat(result.data().id()).startsWith("P-");
        assertThat(result.data().status()).isEqualTo("CREATED");
        assertThat(result.data().client().name()).isEqualTo("Client One");
    }

    @Test
    void createProposalRejectsInvalidRequest() {
        var emptyAccountsRequest = new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                List.of(),
                new RiskRequest("R2", "Moderate"),
                List.of(new SecurityRequest("S1", "AAPL", "037833100", "US0378331005")),
                new AmountRequest("USD", new BigDecimal("50000.00"))
        );
        var nonPositiveAmountRequest = new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                List.of(new AccountRequest("C-FA01-1-A1", "OPEN")),
                new RiskRequest("R2", "Moderate"),
                List.of(new SecurityRequest("S1", "AAPL", "037833100", "US0378331005")),
                new AmountRequest("USD", BigDecimal.ZERO)
        );

        var emptyAccountsResult = mcpTools.createProposal(emptyAccountsRequest);
        var nonPositiveAmountResult = mcpTools.createProposal(nonPositiveAmountRequest);

        assertThat(emptyAccountsResult.success()).isFalse();
        assertThat(emptyAccountsResult.error()).isNotNull();
        assertThat(emptyAccountsResult.error().code()).isEqualTo("INVALID_PROPOSAL_REQUEST");
        assertThat(emptyAccountsResult.error().hint()).isNotBlank();

        assertThat(nonPositiveAmountResult.success()).isFalse();
        assertThat(nonPositiveAmountResult.error()).isNotNull();
        assertThat(nonPositiveAmountResult.error().code()).isEqualTo("INVALID_PROPOSAL_REQUEST");
        assertThat(nonPositiveAmountResult.error().hint()).isNotBlank();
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
