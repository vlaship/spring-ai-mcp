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
        @Nullable List<String> suggestions,
        @Nullable List<RagCitationResponse> citations,
        @Nullable List<ChartBlockResponse> charts
) {

    public AnswerResponse(UUID chatId, @Nullable String answer) {
        this(chatId, answer, null, null, null, null);
    }

    public static AnswerResponse completed(UUID chatId, @Nullable String answer) {
        return new AnswerResponse(chatId, answer, null, null, null, null);
    }

    public static AnswerResponse completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions
    ) {
        return completed(chatId, answer, suggestions, null, null);
    }

    public static AnswerResponse completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions,
            @Nullable List<RagCitationResponse> citations
    ) {
        return completed(chatId, answer, suggestions, citations, null);
    }

    public static AnswerResponse completed(
            UUID chatId,
            @Nullable String answer,
            @Nullable List<String> suggestions,
            @Nullable List<RagCitationResponse> citations,
            @Nullable List<ChartBlockResponse> charts
    ) {
        return new AnswerResponse(
                chatId,
                answer,
                null,
                suggestions == null ? null : List.copyOf(suggestions),
                citations == null || citations.isEmpty() ? null : List.copyOf(citations),
                charts == null || charts.isEmpty() ? null : List.copyOf(charts)
        );
    }

    public static AnswerResponse pending(UUID chatId, List<PendingToolCallResponse> pendingToolCalls) {
        return new AnswerResponse(chatId, null, List.copyOf(pendingToolCalls), null, null, null);
    }
}
