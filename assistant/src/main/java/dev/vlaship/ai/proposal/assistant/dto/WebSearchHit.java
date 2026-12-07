package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

public record WebSearchHit(
        String title,
        @Nullable String snippet,
        @Nullable String url
) {
}
