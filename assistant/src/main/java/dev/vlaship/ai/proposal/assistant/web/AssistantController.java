package dev.vlaship.ai.proposal.assistant.web;

import static dev.vlaship.ai.proposal.assistant.AssistantConstants.USER_HEADER;

import dev.vlaship.ai.proposal.assistant.dto.AnswerResponse;
import dev.vlaship.ai.proposal.assistant.dto.AnswerStreamEvent;
import dev.vlaship.ai.proposal.assistant.dto.ToolCallDecisionsRequest;
import dev.vlaship.ai.proposal.assistant.service.ChatAssistantService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

import reactor.core.publisher.Flux;

@Validated
@RestController
@RequiredArgsConstructor
public class AssistantController {

    private final ChatAssistantService chatAssistantService;

    @GetMapping("/ask")
    ResponseEntity<AnswerResponse> ask(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @RequestParam("question") @NotBlank String question,
            @RequestParam(value = "chatId", required = false) UUID chatId,
            @RequestParam(value = "ragFilter", required = false) String ragFilter
    ) {
        return ResponseEntity.ok(chatAssistantService.ask(userId, question, chatId, ragFilter));
    }

    @PostMapping("/ask/decisions")
    ResponseEntity<AnswerResponse> decide(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @Valid @RequestBody ToolCallDecisionsRequest request
    ) {
        return ResponseEntity.ok(chatAssistantService.decide(userId, request));
    }

    @GetMapping(value = "/ask/stream", produces = MediaType.APPLICATION_NDJSON_VALUE)
    Flux<AnswerStreamEvent> askStream(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @RequestParam("question") @NotBlank String question,
            @RequestParam(value = "chatId", required = false) UUID chatId,
            @RequestParam(value = "ragFilter", required = false) String ragFilter
    ) {
        return chatAssistantService.askStream(userId, question, chatId, ragFilter);
    }

    @PostMapping(value = "/ask/multimodal", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_NDJSON_VALUE)
    Flux<AnswerStreamEvent> askMultimodal(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @RequestParam(value = "question", required = false) @Nullable String question,
            @RequestParam(value = "chatId", required = false) @Nullable UUID chatId,
            @RequestParam(value = "ragFilter", required = false) @Nullable String ragFilter,
            @RequestParam(value = "files", required = false) MultipartFile @Nullable [] files
    ) {
        return chatAssistantService.askMultimodalStream(userId, question, chatId, ragFilter, files);
    }
}
