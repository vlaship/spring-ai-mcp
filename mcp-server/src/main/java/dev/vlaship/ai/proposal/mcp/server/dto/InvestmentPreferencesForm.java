package dev.vlaship.ai.proposal.mcp.server.dto;

import org.jspecify.annotations.Nullable;

/**
 * Structured elicitation schema for currency and investment horizon.
 */
public record InvestmentPreferencesForm(
        @Nullable String currency,
        @Nullable Integer horizonYears
) {
}
