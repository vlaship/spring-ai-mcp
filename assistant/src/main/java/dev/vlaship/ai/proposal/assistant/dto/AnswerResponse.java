package dev.vlaship.ai.proposal.assistant.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnswerResponse(
        UUID chatId,
        @Nullable String answer,
        @Nullable List<PendingToolCallResponse> pendingToolCalls,
        @Nullable List<String> suggestions
) {

    public AnswerResponse(UUID chatId, @Nullable String answer) {
        this(chatId, answer, null, null);
    }

    public static AnswerResponse completed(UUID chatId, @Nullable String answer) {
        return new AnswerResponse(chatId, answer, null, null);
    }

    public static AnswerResponse completed(UUID chatId, @Nullable String answer, @Nullable List<String> suggestions) {
        return new AnswerResponse(
                chatId,
                answer,
                null,
                suggestions == null ? null : List.copyOf(suggestions)
        );
    }

    public static AnswerResponse pending(UUID chatId, List<PendingToolCallResponse> pendingToolCalls) {
        return new AnswerResponse(chatId, null, List.copyOf(pendingToolCalls), null);
    }
}
