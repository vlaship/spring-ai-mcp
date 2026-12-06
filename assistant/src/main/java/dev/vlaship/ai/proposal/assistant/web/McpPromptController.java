package dev.vlaship.ai.proposal.assistant.web;

import static dev.vlaship.ai.proposal.assistant.AssistantConstants.USER_HEADER;

import dev.vlaship.ai.proposal.assistant.dto.McpPromptRenderRequest;
import dev.vlaship.ai.proposal.assistant.dto.McpPromptRenderResponse;
import dev.vlaship.ai.proposal.assistant.dto.McpPromptSummaryResponse;
import dev.vlaship.ai.proposal.assistant.service.McpPromptService;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/mcp/prompts")
@RequiredArgsConstructor
public class McpPromptController {

    private final McpPromptService mcpPromptService;

    @GetMapping
    public List<McpPromptSummaryResponse> listPrompts(
            @RequestHeader(name = USER_HEADER) @NotNull UUID userId
    ) {
        return mcpPromptService.listPrompts();
    }

    @PostMapping("/{name}")
    public ResponseEntity<McpPromptRenderResponse> renderPrompt(
            @RequestHeader(name = USER_HEADER) @NotNull UUID userId,
            @PathVariable("name") String name,
            @RequestBody(required = false) @Nullable McpPromptRenderRequest request
    ) {
        var arguments = request == null ? null : request.arguments();
        return ResponseEntity.ok(mcpPromptService.renderPrompt(name, arguments));
    }
}
