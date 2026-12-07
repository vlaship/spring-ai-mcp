package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record ChartSegmentResponse(
        String label,
        double value,
        @Nullable String color
) {
}
