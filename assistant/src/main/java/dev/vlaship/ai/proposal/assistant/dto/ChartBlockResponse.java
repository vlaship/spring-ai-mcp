package dev.vlaship.ai.proposal.assistant.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChartBlockResponse(
        String type,
        @Nullable String title,
        List<ChartSegmentResponse> segments
) {

    public ChartBlockResponse {
        type = type == null ? "bar" : type.trim().toLowerCase();
        if (!"bar".equals(type) && !"donut".equals(type)) {
            type = "bar";
        }
        segments = segments == null ? List.of() : List.copyOf(segments);
    }
}
