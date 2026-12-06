package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.AmountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.MetricsResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class MetricsService {

    private static final Map<String, BigDecimal> YIELD_BY_TICKER = Map.of(
            "AAPL", new BigDecimal("0.0150"),
            "MSFT", new BigDecimal("0.0120"),
            "GOOGL", new BigDecimal("0.0000")
    );

    private static final Map<String, BigDecimal> VOL_BY_TICKER = Map.of(
            "AAPL", new BigDecimal("0.2200"),
            "MSFT", new BigDecimal("0.2000"),
            "GOOGL", new BigDecimal("0.2500")
    );

    private static final BigDecimal DEFAULT_YIELD = new BigDecimal("0.0100");
    private static final BigDecimal DEFAULT_VOL = new BigDecimal("0.1800");

    public MetricsResponse calculate(List<SecurityRequest> securities, AmountRequest amount) {
        if (securities == null || securities.isEmpty()) {
            throw new IllegalArgumentException("securities must not be empty");
        }
        if (amount == null || amount.currency() == null || amount.currency().isBlank()
                || amount.value() == null || amount.value().signum() <= 0) {
            throw new IllegalArgumentException("amount must have non-blank currency and positive value");
        }

        var seen = new HashSet<String>();
        for (var security : securities) {
            if (security == null || security.id() == null || security.id().isBlank()) {
                throw new IllegalArgumentException("security id must not be blank");
            }
            if (!seen.add(security.id())) {
                throw new IllegalArgumentException("duplicate security id: " + security.id());
            }
        }

        var weight = BigDecimal.ONE.divide(BigDecimal.valueOf(securities.size()), 8, RoundingMode.HALF_UP);
        var portfolioYield = BigDecimal.ZERO;
        var portfolioVol = BigDecimal.ZERO;
        for (var security : securities) {
            var ticker = security.ticker() == null ? "" : security.ticker().trim().toUpperCase(Locale.ROOT);
            portfolioYield = portfolioYield.add(YIELD_BY_TICKER.getOrDefault(ticker, DEFAULT_YIELD).multiply(weight));
            portfolioVol = portfolioVol.add(VOL_BY_TICKER.getOrDefault(ticker, DEFAULT_VOL).multiply(weight));
        }
        portfolioYield = portfolioYield.setScale(4, RoundingMode.HALF_UP);
        portfolioVol = portfolioVol.setScale(4, RoundingMode.HALF_UP);
        var expectedIncome = amount.value().multiply(portfolioYield).setScale(2, RoundingMode.HALF_UP);

        log.info("calculateMetrics securities={} yield={} vol={} income={}",
                securities.size(), portfolioYield, portfolioVol, expectedIncome);
        return new MetricsResponse(portfolioYield, portfolioVol, expectedIncome, amount.currency());
    }
}
