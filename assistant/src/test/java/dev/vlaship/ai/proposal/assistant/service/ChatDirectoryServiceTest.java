package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.model.Chat;
import dev.vlaship.ai.proposal.assistant.model.SessionTraceEvent;
import dev.vlaship.ai.proposal.assistant.repository.ChatMemoryRepository;
import dev.vlaship.ai.proposal.assistant.repository.ChatRepository;
import dev.vlaship.ai.proposal.assistant.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatDirectoryServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ChatRepository chatRepository;
    @Mock
    private ChatMemoryRepository chatMemoryRepository;

    private ChatDirectoryService service;

    @BeforeEach
    void setUp() {
        service = new ChatDirectoryService(
                userRepository,
                chatRepository,
                chatMemoryRepository,
                JsonMapper.builder().build()
        );
    }

    @Test
    void findChatTraceReturnsParsedEventsForOwner() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        when(chatRepository.findByChatIdAndUserId(chatId, userId))
                .thenReturn(Optional.of(new Chat(chatId, userId, "Trace chat", Instant.parse("2026-12-06T00:00:00Z"))));
        when(chatMemoryRepository.findTraceEvents(chatId)).thenReturn(List.of(
                new SessionTraceEvent(
                        1L,
                        "evt-1",
                        Instant.parse("2026-12-06T00:00:01Z"),
                        "MESSAGE",
                        "USER",
                        "Hello",
                        "{\"role\":\"USER\"}",
                        false,
                        "{\"source\":\"test\"}"
                ),
                new SessionTraceEvent(
                        2L,
                        "evt-2",
                        Instant.parse("2026-12-06T00:00:02Z"),
                        "TOOL",
                        null,
                        null,
                        "not-json",
                        true,
                        "{}"
                )
        ));

        var trace = service.findChatTrace(userId, chatId);

        assertThat(trace.chatId()).isEqualTo(chatId);
        assertThat(trace.events()).hasSize(2);
        assertThat(trace.events().getFirst().eventType()).isEqualTo("MESSAGE");
        assertThat(trace.events().getFirst().payload().toString()).contains("USER");
        assertThat(trace.events().get(1).payload()).isEqualTo("not-json");
        assertThat(trace.events().get(1).synthetic()).isTrue();
    }

    @Test
    void findChatTraceThrowsWhenChatMissing() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        when(chatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findChatTrace(userId, chatId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Chat");
    }
}
