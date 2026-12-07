package dev.vlaship.ai.proposal.assistant.tools;

import dev.vlaship.ai.proposal.assistant.config.ExternalSearchProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExternalMarketToolsTest {

    @Test
    void webSearchParsesHitsAndFailsSoft() {
        var builder = RestClient.builder().baseUrl("https://api.tavily.com");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.tavily.com/search"))
                .andRespond(withSuccess("""
                        {"results":[{"title":"Fed hold","content":"Rates steady","url":"https://example.com/a"}]}
                        """, MediaType.APPLICATION_JSON));

        var props = new ExternalSearchProperties(
                "tvly-test",
                null,
                "https://api.tavily.com",
                "https://finnhub.io/api/v1"
        );
        var tools = new ExternalMarketTools.WebSearchTools(props, builder);

        var result = tools.webSearch("fed rates");
        assertThat(result.hits()).hasSize(1);
        assertThat(result.hits().getFirst().title()).isEqualTo("Fed hold");
        assertThat(result.hits().getFirst().url()).isEqualTo("https://example.com/a");
        server.verify();

        server.reset();
        server.expect(requestTo("https://api.tavily.com/search"))
                .andRespond(withServerError());
        var soft = tools.webSearch("crash");
        assertThat(soft.hits()).hasSize(1);
        assertThat(soft.hits().getFirst().title()).isEqualTo("Search unavailable");
        server.verify();
    }

    @Test
    void marketSnapshotParsesQuote() {
        var builder = RestClient.builder().baseUrl("https://finnhub.io/api/v1");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://finnhub.io/api/v1/quote?symbol=AAPL&token=finnhub-test"))
                .andRespond(withSuccess("""
                        {"c":190.5,"d":1.2,"dp":0.63,"h":191,"l":189,"o":189.5,"pc":189.3}
                        """, MediaType.APPLICATION_JSON));

        var props = new ExternalSearchProperties(
                null,
                "finnhub-test",
                "https://api.tavily.com",
                "https://finnhub.io/api/v1"
        );
        var tools = new ExternalMarketTools.MarketSnapshotTools(props, builder);

        var snapshot = tools.getMarketSnapshot("aapl");
        assertThat(snapshot.ticker()).isEqualTo("AAPL");
        assertThat(snapshot.currentPrice()).isEqualTo(190.5);
        assertThat(snapshot.percentChange()).isEqualTo(0.63);
        assertThat(snapshot.sourceUrl()).contains("/quote?symbol=AAPL");
        server.verify();
    }

    @Test
    void propertiesGateEnabledFlags() {
        assertThat(new ExternalSearchProperties(null, null, null, null).webSearchEnabled()).isFalse();
        assertThat(new ExternalSearchProperties(" ", "key", null, null).webSearchEnabled()).isFalse();
        assertThat(new ExternalSearchProperties("tvly", " ", null, null).marketSnapshotEnabled()).isFalse();
        assertThat(new ExternalSearchProperties("tvly", "fh", null, null).webSearchEnabled()).isTrue();
        assertThat(new ExternalSearchProperties("tvly", "fh", null, null).marketSnapshotEnabled()).isTrue();
    }
}
