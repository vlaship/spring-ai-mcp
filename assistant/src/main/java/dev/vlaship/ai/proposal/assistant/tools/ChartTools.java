package dev.vlaship.ai.proposal.assistant.tools;

import dev.vlaship.ai.proposal.assistant.config.ChartBridge;
import dev.vlaship.ai.proposal.assistant.dto.ChartBlockResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChartSegmentResponse;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class ChartTools {

    @Tool(description = """
            Emit an inline chart for the advisor UI (bar or donut).
            Use for asset allocation, model weights, or simple comparisons.
            Call once per chart. Segments must have non-blank labels and positive values.
            """)
    public String emitChart(
            @ToolParam(description = "Chart type: bar or donut.") String type,
            @ToolParam(description = "Short chart title.", required = false) @Nullable String title,
            @ToolParam(description = "Segment labels in display order.") List<String> labels,
            @ToolParam(description = "Segment values aligned with labels (positive numbers).") List<Double> values,
            ToolContext toolContext
    ) {
        var segments = buildSegments(labels, values);
        if (segments.isEmpty()) {
            return "Chart rejected: need at least one segment with a non-blank label and positive value.";
        }

        var chart = new ChartBlockResponse(type, StringUtils.trimToNull(title), segments);
        var bridge = bridgeFrom(toolContext);
        if (bridge != null) {
            bridge.add(chart);
        }
        return "Chart queued for UI: type=" + chart.type()
                + ", title=" + (chart.title() == null ? "(none)" : chart.title())
                + ", segments=" + chart.segments().size();
    }

    private static List<ChartSegmentResponse> buildSegments(
            @Nullable List<String> labels,
            @Nullable List<Double> values
    ) {
        if (labels == null || values == null || labels.isEmpty() || values.isEmpty()) {
            return List.of();
        }
        int size = Math.min(labels.size(), values.size());
        var segments = new ArrayList<ChartSegmentResponse>(size);
        for (int i = 0; i < size; i++) {
            var label = StringUtils.trimToNull(labels.get(i));
            var value = values.get(i);
            if (label == null || value == null || !Double.isFinite(value) || value <= 0) {
                continue;
            }
            segments.add(new ChartSegmentResponse(label, value, null));
        }
        return List.copyOf(segments);
    }

    private static @Nullable ChartBridge bridgeFrom(@Nullable ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            return null;
        }
        Map<String, Object> context = toolContext.getContext();
        Object raw = context.get(ChartBridge.TOOL_CONTEXT_KEY);
        return raw instanceof ChartBridge bridge ? bridge : null;
    }
}
