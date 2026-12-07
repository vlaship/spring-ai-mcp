package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.tools.ChartTools;
import dev.vlaship.ai.proposal.assistant.tools.ExternalMarketTools;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExternalToolsSpringTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class);

    @Test
    void blankKeysOmitExternalToolsButKeepEmitChart() {
        contextRunner
                .withPropertyValues(
                        "assistant.external.web-search-api-key=",
                        "assistant.external.market-data-api-key="
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(ExternalMarketTools.WebSearchTools.class);
                    assertThat(context).doesNotHaveBean(ExternalMarketTools.MarketSnapshotTools.class);
                    assertThat(context).hasSingleBean(ChartTools.class);

                    var names = toolNames(context.getBean("localAssistantTools", ToolCallbackProvider.class));
                    assertThat(names).contains("emitChart");
                    assertThat(names).doesNotContain("webSearch", "getMarketSnapshot");
                });
    }

    @Test
    void nonBlankKeysRegisterExternalTools() {
        contextRunner
                .withPropertyValues(
                        "assistant.external.web-search-api-key=tvly-test",
                        "assistant.external.market-data-api-key=finnhub-test"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ExternalMarketTools.WebSearchTools.class);
                    assertThat(context).hasSingleBean(ExternalMarketTools.MarketSnapshotTools.class);

                    var names = toolNames(context.getBean("localAssistantTools", ToolCallbackProvider.class));
                    assertThat(names).contains("emitChart", "webSearch", "getMarketSnapshot");
                });
    }

    @Test
    void cacheableProxyHitsHttpOnceAndSkipsFailures() {
        contextRunner
                .withPropertyValues(
                        "assistant.external.web-search-api-key=tvly-test",
                        "assistant.external.market-data-api-key=finnhub-test",
                        "assistant.external.tavily-base-url=https://api.tavily.com",
                        "assistant.external.finnhub-base-url=https://finnhub.io/api/v1"
                )
                .run(context -> {
                    var builder = context.getBean(RestClient.Builder.class);
                    var server = MockRestServiceServer.bindTo(builder).build();
                    var webSearch = context.getBean(ExternalMarketTools.WebSearchTools.class);
                    var market = context.getBean(ExternalMarketTools.MarketSnapshotTools.class);
                    var cacheManager = context.getBean(CacheManager.class);

                    server.expect(requestTo("https://api.tavily.com/search"))
                            .andRespond(withSuccess("""
                                    {"results":[{"title":"Fed","content":"hold","url":"https://ex.com"}]}
                                    """, MediaType.APPLICATION_JSON));
                    assertThat(webSearch.webSearch(" Fed Rates ").hits()).hasSize(1);
                    assertThat(webSearch.webSearch("fed rates").hits()).hasSize(1);
                    server.verify();

                    server.reset();
                    server.expect(requestTo("https://api.tavily.com/search"))
                            .andRespond(withServerError());
                    assertThat(webSearch.webSearch("crash").hits().getFirst().title())
                            .isEqualTo("Search unavailable");
                    assertThat(cacheManager.getCache(CacheConfig.WEB_SEARCH_CACHE).get("crash")).isNull();

                    server.reset();
                    server.expect(requestTo("https://finnhub.io/api/v1/quote?symbol=AAPL&token=finnhub-test"))
                            .andRespond(withSuccess("""
                                    {"c":190.5,"d":1.2,"dp":0.63,"h":191,"l":189,"o":189.5,"pc":189.3}
                                    """, MediaType.APPLICATION_JSON));
                    assertThat(market.getMarketSnapshot("aapl").currentPrice()).isEqualTo(190.5);
                    assertThat(market.getMarketSnapshot("AAPL").currentPrice()).isEqualTo(190.5);
                    server.verify();

                    server.reset();
                    server.expect(requestTo("https://finnhub.io/api/v1/quote?symbol=BAD&token=finnhub-test"))
                            .andRespond(withServerError());
                    assertThat(market.getMarketSnapshot("BAD").currentPrice()).isNull();
                    assertThat(cacheManager.getCache(CacheConfig.MARKET_SNAPSHOT_CACHE).get("BAD")).isNull();
                });
    }

    private static java.util.List<String> toolNames(ToolCallbackProvider provider) {
        return Arrays.stream(provider.getToolCallbacks())
                .map(callback -> callback.getToolDefinition().name())
                .toList();
    }

    @Configuration
    @Import({CacheConfig.class, ExternalToolsConfiguration.class, ChartTools.class})
    @EnableConfigurationProperties(ExternalSearchProperties.class)
    static class TestConfig {

        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }

        @Bean("localAssistantTools")
        ToolCallbackProvider localAssistantTools(
                ChartTools chartTools,
                ObjectProvider<ExternalMarketTools.WebSearchTools> webSearchTools,
                ObjectProvider<ExternalMarketTools.MarketSnapshotTools> marketSnapshotTools
        ) {
            var toolObjects = new ArrayList<Object>();
            toolObjects.add(chartTools);
            webSearchTools.ifAvailable(toolObjects::add);
            marketSnapshotTools.ifAvailable(toolObjects::add);
            return MethodToolCallbackProvider.builder()
                    .toolObjects(toolObjects.toArray())
                    .build();
        }
    }
}
