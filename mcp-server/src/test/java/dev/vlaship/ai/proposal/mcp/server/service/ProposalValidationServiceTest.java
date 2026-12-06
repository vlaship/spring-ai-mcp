package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.AmountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import dev.vlaship.ai.proposal.mcp.server.model.Account;
import dev.vlaship.ai.proposal.mcp.server.model.Client;
import dev.vlaship.ai.proposal.mcp.server.model.Risk;
import dev.vlaship.ai.proposal.mcp.server.repository.ProposalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProposalValidationServiceTest {

    @Mock
    private ProposalRepository repository;

    @InjectMocks
    private ProposalValidationService service;

    @Test
    void validateFlagsClosedAccountAndConcentration() {
        when(repository.findClientById("C-FA01-1")).thenReturn(Optional.of(new Client("C-FA01-1", "Client One")));
        when(repository.findRiskById("R2")).thenReturn(Optional.of(new Risk("R2", "Moderate")));
        when(repository.findAccountById("C-FA01-1-A2")).thenReturn(Optional.of(new Account("C-FA01-1-A2", "CLOSED")));
        when(repository.findAccountClientId("C-FA01-1-A2")).thenReturn(Optional.of("C-FA01-1"));

        var result = service.validate(new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                List.of(new AccountRequest("C-FA01-1-A2", "CLOSED")),
                new RiskRequest("R2", "Moderate"),
                List.of(new SecurityRequest("S1", "AAPL", "037833100", "US0378331005")),
                new AmountRequest("USD", new BigDecimal("1000"))
        ));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anyMatch(e -> e.contains("CLOSED"));
        assertThat(result.warnings()).anyMatch(w -> w.contains("Concentration"));
    }

    @Test
    void validateRejectsNullAndDuplicateIds() {
        when(repository.findClientById("C-FA01-1")).thenReturn(Optional.of(new Client("C-FA01-1", "Client One")));
        when(repository.findRiskById("R2")).thenReturn(Optional.of(new Risk("R2", "Moderate")));

        var result = service.validate(new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                java.util.Arrays.asList(new AccountRequest("A1", "OPEN"), null),
                new RiskRequest("R2", "Moderate"),
                List.of(
                        new SecurityRequest("S1", "AAPL", "1", "1"),
                        new SecurityRequest("S1", "AAPL", "1", "1")
                ),
                new AmountRequest("USD", new BigDecimal("1000"))
        ));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anyMatch(e -> e.contains("Account id"));
        assertThat(result.errors()).anyMatch(e -> e.contains("Duplicate security"));
    }

    @Test
    void validateAcceptsMatchingModelSecurities() {
        when(repository.findClientById("C-FA01-1")).thenReturn(Optional.of(new Client("C-FA01-1", "Client One")));
        when(repository.findRiskById("R2")).thenReturn(Optional.of(new Risk("R2", "Moderate")));
        when(repository.findAccountById("C-FA01-1-A1")).thenReturn(Optional.of(new Account("C-FA01-1-A1", "OPEN")));
        when(repository.findAccountClientId("C-FA01-1-A1")).thenReturn(Optional.of("C-FA01-1"));
        when(repository.modelContainsExactSecurities(eq("R2"), anyList())).thenReturn(true);

        var result = service.validate(new CreateProposalRequest(
                new ClientRequest("C-FA01-1", "Client One"),
                List.of(new AccountRequest("C-FA01-1-A1", "OPEN")),
                new RiskRequest("R2", "Moderate"),
                List.of(
                        new SecurityRequest("S1", "AAPL", "037833100", "US0378331005"),
                        new SecurityRequest("S2", "MSFT", "594918104", "US5949181045")
                ),
                new AmountRequest("USD", new BigDecimal("50000"))
        ));

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }
}
