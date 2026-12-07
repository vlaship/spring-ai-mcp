package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.dto.ChartBlockResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * Request-scoped collector for {@code emitChart} tool results.
 * Pass via ChatClient {@code toolContext} under {@link #TOOL_CONTEXT_KEY}.
 */
public final class ChartBridge {

    public static final String TOOL_CONTEXT_KEY = "chartBridge";

    private final List<ChartBlockResponse> charts = new ArrayList<>();

    public synchronized void add(ChartBlockResponse chart) {
        if (chart != null && !chart.segments().isEmpty()) {
            charts.add(chart);
        }
    }

    public synchronized List<ChartBlockResponse> snapshot() {
        return List.copyOf(charts);
    }
}
