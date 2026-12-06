package dev.vlaship.ai.proposal.mcp.server.dto;

import java.math.BigDecimal;

public record MetricsResponse(
        BigDecimal portfolioYield,
        BigDecimal portfolioVolatility,
        BigDecimal expectedIncome,
        String currency
) {
}
