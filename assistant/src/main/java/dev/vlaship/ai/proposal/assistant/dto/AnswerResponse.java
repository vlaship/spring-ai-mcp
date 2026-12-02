package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record AnswerResponse(UUID chatId, @Nullable String answer) {
}
