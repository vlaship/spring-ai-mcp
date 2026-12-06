package dev.vlaship.ai.proposal.assistant.tools;

import dev.vlaship.ai.proposal.assistant.config.ChartBridge;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ChartToolsTest {

    private final ChartTools tools = new ChartTools();

    @Test
    void emitChartQueuesValidSegmentsOnBridge() {
        var bridge = new ChartBridge();
        var context = new ToolContext(Map.of(ChartBridge.TOOL_CONTEXT_KEY, bridge));

        var result = tools.emitChart(
                "donut",
                "Allocation",
                List.of("Equity", "Bond", " "),
                List.of(60.0, 40.0, 5.0),
                context
        );

        assertThat(result).contains("segments=2");
        assertThat(bridge.snapshot()).hasSize(1);
        var chart = bridge.snapshot().getFirst();
        assertThat(chart.type()).isEqualTo("donut");
        assertThat(chart.title()).isEqualTo("Allocation");
        assertThat(chart.segments()).hasSize(2);
        assertThat(chart.segments().getFirst().label()).isEqualTo("Equity");
        assertThat(chart.segments().getFirst().value()).isEqualTo(60.0);
    }

    @Test
    void emitChartRejectsEmptySegments() {
        var bridge = new ChartBridge();
        var context = new ToolContext(Map.of(ChartBridge.TOOL_CONTEXT_KEY, bridge));

        var result = tools.emitChart("bar", null, List.of(" "), List.of(-1.0), context);

        assertThat(result).contains("rejected");
        assertThat(bridge.snapshot()).isEmpty();
    }

    @Test
    void emitChartRejectsNonFiniteValues() {
        var bridge = new ChartBridge();
        var context = new ToolContext(Map.of(ChartBridge.TOOL_CONTEXT_KEY, bridge));

        var result = tools.emitChart(
                "donut",
                "Bad",
                List.of("Inf", "NaN", "Ok"),
                List.of(Double.POSITIVE_INFINITY, Double.NaN, 12.0),
                context
        );

        assertThat(result).contains("segments=1");
        assertThat(bridge.snapshot().getFirst().segments()).hasSize(1);
        assertThat(bridge.snapshot().getFirst().segments().getFirst().label()).isEqualTo("Ok");
    }

    @Test
    void emitChartNormalizesUnknownTypeToBar() {
        var bridge = new ChartBridge();
        var context = new ToolContext(Map.of(ChartBridge.TOOL_CONTEXT_KEY, bridge));

        tools.emitChart("pie", "Weights", List.of("A"), List.of(1.0), context);

        assertThat(bridge.snapshot().getFirst().type()).isEqualTo("bar");
    }
}
