package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.Map;

public record EmbeddingDocumentRequest(
        Object content,
        @Nullable Map<String, Object> metadata
) {
}
