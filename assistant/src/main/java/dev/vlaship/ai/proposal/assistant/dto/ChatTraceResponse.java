package dev.vlaship.ai.proposal.assistant.dto;

import java.util.List;
import java.util.UUID;

public record ChatTraceResponse(
        UUID chatId,
        List<ChatTraceEventResponse> events
) {
}
