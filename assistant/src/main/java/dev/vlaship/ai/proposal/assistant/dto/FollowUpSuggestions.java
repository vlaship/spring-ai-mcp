package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record FollowUpSuggestions(
        @Nullable List<String> suggestions
) {
}
