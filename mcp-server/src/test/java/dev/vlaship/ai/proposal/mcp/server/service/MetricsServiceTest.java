package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.AmountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MetricsServiceTest {

    private final MetricsService service = new MetricsService();

    @Test
    void calculateReturnsEqualWeightMetrics() {
        var result = service.calculate(
                List.of(
                        new SecurityRequest("S1", "AAPL", "037833100", "US0378331005"),
                        new SecurityRequest("S2", "MSFT", "594918104", "US5949181045")
                ),
                new AmountRequest("USD", new BigDecimal("10000"))
        );
        assertThat(result.portfolioYield()).isEqualByComparingTo("0.0135");
        assertThat(result.expectedIncome()).isEqualByComparingTo("135.00");
        assertThat(result.currency()).isEqualTo("USD");
    }

    @Test
    void calculateRejectsNullOrDuplicateSecurities() {
        assertThatThrownBy(() -> service.calculate(
                Arrays.asList(new SecurityRequest("S1", "AAPL", "1", "1"), null),
                new AmountRequest("USD", BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calculate(
                List.of(
                        new SecurityRequest("S1", "AAPL", "1", "1"),
                        new SecurityRequest("S1", "AAPL", "1", "1")
                ),
                new AmountRequest("USD", BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate");
    }
}
