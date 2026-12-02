package dev.vlaship.ai.proposal.mcp.server.dto;

import java.math.BigDecimal;

public record AmountResponse(String currency, BigDecimal value) {
}
