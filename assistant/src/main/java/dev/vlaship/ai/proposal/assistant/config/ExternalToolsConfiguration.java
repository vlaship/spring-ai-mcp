package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.tools.ExternalMarketTools;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(ExternalSearchProperties.class)
public class ExternalToolsConfiguration {

    @Bean
    @ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${assistant.external.web-search-api-key:}')")
    ExternalMarketTools.WebSearchTools webSearchTools(
            ExternalSearchProperties properties,
            RestClient.Builder restClientBuilder
    ) {
        return new ExternalMarketTools.WebSearchTools(properties, restClientBuilder);
    }

    @Bean
    @ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${assistant.external.market-data-api-key:}')")
    ExternalMarketTools.MarketSnapshotTools marketSnapshotTools(
            ExternalSearchProperties properties,
            RestClient.Builder restClientBuilder
    ) {
        return new ExternalMarketTools.MarketSnapshotTools(properties, restClientBuilder);
    }
}
