package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

public record EmbeddingDocumentResponse(
        UUID id,
        @Nullable String title,
        @Nullable String content,
        @Nullable Map<String, Object> metadata
) {
}
