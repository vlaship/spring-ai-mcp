package dev.vlaship.ai.proposal.assistant.web;

import dev.vlaship.ai.proposal.assistant.dto.ChatTraceEventResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChatTraceResponse;
import dev.vlaship.ai.proposal.assistant.service.ChatDirectoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class ChatDirectoryControllerTest {

    @Mock
    private ChatDirectoryService chatDirectoryService;

    private ChatDirectoryController controller;

    @BeforeEach
    void setUp() {
        controller = new ChatDirectoryController(chatDirectoryService);
    }

    @Test
    void chatTraceDelegatesToService() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var expected = new ChatTraceResponse(chatId, List.of(
                new ChatTraceEventResponse(
                        1L,
                        "evt-1",
                        Instant.parse("2026-12-06T00:00:01Z"),
                        "MESSAGE",
                        "USER",
                        "Hello",
                        Map.of("role", "USER"),
                        false,
                        Map.of()
                )
        ));
        when(chatDirectoryService.findChatTrace(userId, chatId)).thenReturn(expected);

        var response = controller.chatTrace(userId, chatId);

        assertThat(response).isEqualTo(expected);
    }

    @Test
    void chatTracePropagatesNotFound() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        when(chatDirectoryService.findChatTrace(userId, chatId))
                .thenThrow(new ResponseStatusException(NOT_FOUND, "Chat missing"));

        assertThatThrownBy(() -> controller.chatTrace(userId, chatId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Chat missing");
    }
}
