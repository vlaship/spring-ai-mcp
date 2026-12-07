package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record MarketSnapshotResult(
        String ticker,
        @Nullable Double currentPrice,
        @Nullable Double change,
        @Nullable Double percentChange,
        @Nullable Double high,
        @Nullable Double low,
        @Nullable Double open,
        @Nullable Double previousClose,
        @Nullable String sourceUrl
) {
}
