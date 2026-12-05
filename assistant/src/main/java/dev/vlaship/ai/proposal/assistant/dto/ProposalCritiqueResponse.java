package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;

public record ProposalCritiqueResponse(
        @Nullable List<String> strengths,
        @Nullable List<String> risks,
        @Nullable List<String> clientQuestions
) {
}
