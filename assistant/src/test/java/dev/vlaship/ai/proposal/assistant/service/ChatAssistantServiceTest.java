package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.dto.AnswerStreamEvent;
import dev.vlaship.ai.proposal.assistant.model.Chat;
import dev.vlaship.ai.proposal.assistant.repository.ChatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatAssistantServiceTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient proposalAssistantChatClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient summarizeClient;

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private ChatDirectoryService chatDirectoryService;

    private ChatAssistantService service;

    @BeforeEach
    void setUp() {
        service = new ChatAssistantService(
                proposalAssistantChatClient,
                summarizeClient,
                chatRepository,
                chatDirectoryService
        );
    }

    @Test
    void askCreatesChatAndGeneratesTitle() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var savedChat = new Chat(chatId, userId, null, Instant.now());

        when(chatRepository.save(any(Chat.class))).thenReturn(savedChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).call().content())
                .thenReturn("Recommended Moderate Portfolio");
        when(summarizeClient.prompt(anyString()).call().content())
                .thenReturn("Moderate Portfolio Plan");

        var response = service.ask(userId, "Create a proposal for client", null);

        assertThat(response.chatId()).isEqualTo(chatId);
        assertThat(response.answer()).isEqualTo("Recommended Moderate Portfolio");
        verify(chatRepository).save(savedChat.withTitle("Moderate Portfolio Plan"));
    }

    @Test
    void askStreamEmitsDeltaAndCompletedEvents() {
        var userId = UUID.randomUUID();
        var chatId = UUID.randomUUID();
        var existingChat = new Chat(chatId, userId, "Existing Proposal", Instant.now());

        when(chatDirectoryService.findChat(userId, chatId)).thenReturn(existingChat);
        when(proposalAssistantChatClient.prompt().user(anyString())
                .advisors(ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()).stream().content())
                .thenReturn(Flux.just("Hello ", "Advisor"));

        var events = service.askStream(userId, "Summarize portfolio", chatId).collectList().block();

        assertThat(events).isNotNull();
        assertThat(events).hasSize(4);
        assertThat(events).extracting(AnswerStreamEvent::done)
                .containsExactly(false, false, false, true);
        assertThat(events).extracting(AnswerStreamEvent::delta)
                .containsExactly("", "Hello ", "Advisor", null);
        assertThat(events.getLast().answer()).isEqualTo("Hello Advisor");
    }
}
