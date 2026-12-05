package dev.vlaship.ai.proposal.assistant.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ToolStreamEvent(
        String phase,
        String name,
        @Nullable Long durationMs
) {

    public static final String PHASE_STARTED = "started";
    public static final String PHASE_FINISHED = "finished";

    public static ToolStreamEvent started(String name) {
        return new ToolStreamEvent(PHASE_STARTED, name, null);
    }

    public static ToolStreamEvent finished(String name, long durationMs) {
        return new ToolStreamEvent(PHASE_FINISHED, name, durationMs);
    }
}
