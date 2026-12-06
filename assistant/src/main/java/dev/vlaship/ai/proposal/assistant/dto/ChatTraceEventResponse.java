package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

public record ChatTraceEventResponse(
        long seq,
        String id,
        Instant timestamp,
        String eventType,
        @Nullable String messageType,
        @Nullable String messageContent,
        Object payload,
        boolean synthetic,
        Object metadata
) {
}
