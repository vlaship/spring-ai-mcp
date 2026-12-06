package dev.vlaship.ai.proposal.assistant.model;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

public record SessionTraceEvent(
        long seq,
        String id,
        Instant timestamp,
        String eventType,
        @Nullable String messageType,
        @Nullable String messageContent,
        String payload,
        boolean synthetic,
        String metadata
) {
}
