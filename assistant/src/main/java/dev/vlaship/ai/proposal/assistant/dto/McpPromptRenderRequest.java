package dev.vlaship.ai.proposal.assistant.dto;

import org.jspecify.annotations.Nullable;

import java.util.Map;

public record McpPromptRenderRequest(@Nullable Map<String, String> arguments) {
}
