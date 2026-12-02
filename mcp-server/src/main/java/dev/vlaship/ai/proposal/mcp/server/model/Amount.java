package dev.vlaship.ai.proposal.mcp.server.model;

import java.math.BigDecimal;

public record Amount(String currency, BigDecimal value) {}
