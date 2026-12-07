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
        @Nullable List<PendingToolCallResponse> pendingToolCalls,
        @Nullable List<String> suggestions,
        @Nullable ToolStreamEvent toolEvent,
        @Nullable List<RagCitationResponse> citations,
        @Nullable List<ChartBlockResponse> charts
) {

    public static AnswerStreamEvent delta(UUID chatId, String chunk) {
        return new AnswerStreamEvent(chatId, chunk, null, false, null, null, null, null, null, null);
    }

    public static AnswerStreamEvent tool(UUID chatId, ToolStreamEvent toolEvent) {
        return new AnswerStreamEvent(chatId, null, null, false, null, null, null, toolEvent, null, null);
    }

    public static AnswerStreamEvent completed(UUID chatId, @Nullable String answer) {
        return completed(chatId, answer, null, null, null);
    }

    public static AnswerStreamEvent completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions
    ) {
        return completed(chatId, answer, suggestions, null, null);
    }

    public static AnswerStreamEvent completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions,
            @Nullable List<RagCitationResponse> citations
    ) {
        return completed(chatId, answer, suggestions, citations, null);
    }

    public static AnswerStreamEvent completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions,
            @Nullable List<RagCitationResponse> citations,
            @Nullable List<ChartBlockResponse> charts
    ) {
        return new AnswerStreamEvent(
                chatId,
                null,
                answer,
                true,
                null,
                null,
                suggestions == null ? null : List.copyOf(suggestions),
                null,
                citations == null || citations.isEmpty() ? null : List.copyOf(citations),
                charts == null || charts.isEmpty() ? null : List.copyOf(charts)
        );
    }

    public static AnswerStreamEvent pending(UUID chatId, List<PendingToolCallResponse> pendingToolCalls) {
        return new AnswerStreamEvent(
                chatId, null, null, true, null, List.copyOf(pendingToolCalls), null, null, null, null
        );
    }

    public static AnswerStreamEvent error(UUID chatId, String message) {
        return new AnswerStreamEvent(chatId, null, null, true, message, null, null, null, null, null);
    }
}
