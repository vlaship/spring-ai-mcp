package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.dto.ChatMessageResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChatSummaryResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChatTraceEventResponse;
import dev.vlaship.ai.proposal.assistant.dto.ChatTraceResponse;
import dev.vlaship.ai.proposal.assistant.model.Chat;
import dev.vlaship.ai.proposal.assistant.model.User;
import dev.vlaship.ai.proposal.assistant.repository.ChatRepository;
import dev.vlaship.ai.proposal.assistant.repository.ChatMemoryRepository;
import dev.vlaship.ai.proposal.assistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatDirectoryService {

    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final ChatMemoryRepository chatMemoryRepository;
    private final ObjectMapper objectMapper;

    public List<User> findAllUsers() {
        log.debug("Fetching all users");
        return userRepository.findAll();
    }

    public List<ChatSummaryResponse> findChatsByUser(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw notFound("User", userId);
        }
        log.debug("Fetching chats for user={}", userId);
        return chatRepository
                .findByUserId(userId)
                .stream()
                .map(ChatSummaryResponse::from)
                .toList();
    }

    public List<ChatMessageResponse> findChatHistory(UUID userId, UUID chatId) {
        var chat = findChat(userId, chatId);
        log.debug("Fetching chat history for chatId={} (user={})", chatId, userId);
        return chatMemoryRepository
                .findByConversationId(Objects.requireNonNull(chat.chatId()))
                .stream()
                .map(ChatMessageResponse::from)
                .toList();
    }

    public ChatTraceResponse findChatTrace(UUID userId, UUID chatId) {
        var chat = findChat(userId, chatId);
        var resolvedChatId = Objects.requireNonNull(chat.chatId());
        log.debug("Fetching chat trace for chatId={} (user={})", resolvedChatId, userId);
        var events = chatMemoryRepository.findTraceEvents(resolvedChatId).stream()
                .map(event -> new ChatTraceEventResponse(
                        event.seq(),
                        event.id(),
                        event.timestamp(),
                        event.eventType(),
                        event.messageType(),
                        event.messageContent(),
                        parseJsonOrRaw(event.payload()),
                        event.synthetic(),
                        parseJsonOrRaw(event.metadata())
                ))
                .toList();
        return new ChatTraceResponse(resolvedChatId, events);
    }

    private Object parseJsonOrRaw(String value) {
        var trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        try {
            return objectMapper.readTree(trimmed);
        }
        catch (Exception ignored) {
            return value;
        }
    }

    private ResponseStatusException notFound(String resource, UUID id) {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "%s %s not found".formatted(resource, id)
        );
    }

    public Chat findChat(UUID userId, UUID chatId) {
        log.debug("Fetching chatId={} for user={}", chatId, userId);
        return chatRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() -> notFound("Chat", chatId));
    }
}
