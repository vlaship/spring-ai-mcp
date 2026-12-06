package dev.vlaship.ai.proposal.assistant.config;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "assistant.external")
public record ExternalSearchProperties(
        @Nullable String webSearchApiKey,
        @Nullable String marketDataApiKey,
        String tavilyBaseUrl,
        String finnhubBaseUrl
) {

    public ExternalSearchProperties {
        if (tavilyBaseUrl == null || tavilyBaseUrl.isBlank()) {
            tavilyBaseUrl = "https://api.tavily.com";
        }
        if (finnhubBaseUrl == null || finnhubBaseUrl.isBlank()) {
            finnhubBaseUrl = "https://finnhub.io/api/v1";
        }
    }

    public boolean webSearchEnabled() {
        return webSearchApiKey != null && !webSearchApiKey.isBlank();
    }

    public boolean marketSnapshotEnabled() {
        return marketDataApiKey != null && !marketDataApiKey.isBlank();
    }
}
