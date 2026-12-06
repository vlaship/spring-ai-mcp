package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record RagCitationResponse(
        String id,
        @Nullable String title,
        @Nullable String snippet
) {
}
