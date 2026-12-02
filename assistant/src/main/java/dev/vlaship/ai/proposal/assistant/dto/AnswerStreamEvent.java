package dev.vlaship.ai.proposal.assistant.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnswerStreamEvent(
        UUID chatId,
        @Nullable String delta,
        @Nullable String answer,
        boolean done,
        @Nullable String error,
        @Nullable List<PendingToolCallResponse> pendingToolCalls
) {

    public static AnswerStreamEvent delta(UUID chatId, String chunk) {
        return new AnswerStreamEvent(chatId, chunk, null, false, null, null);
    }

    public static AnswerStreamEvent completed(UUID chatId, @Nullable String answer) {
        return new AnswerStreamEvent(chatId, null, answer, true, null, null);
    }

    public static AnswerStreamEvent pending(UUID chatId, List<PendingToolCallResponse> pendingToolCalls) {
        return new AnswerStreamEvent(chatId, null, null, true, null, List.copyOf(pendingToolCalls));
    }

    public static AnswerStreamEvent error(UUID chatId, String message) {
        return new AnswerStreamEvent(chatId, null, null, true, message, null);
    }
}
