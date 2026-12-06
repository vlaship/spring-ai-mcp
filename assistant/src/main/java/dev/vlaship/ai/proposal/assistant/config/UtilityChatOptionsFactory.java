package dev.vlaship.ai.proposal.assistant.config;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.env.Environment;

/**
 * Builds per-client {@link ChatOptions.Builder} for utility ChatClients when
 * {@code assistant.utility.model} is set. Keeps a single {@code ChatModel} bean.
 * Spring AI 2.1 {@code ChatClient.Builder#defaultOptions} takes a builder.
 */
public final class UtilityChatOptionsFactory {

    public static final String UTILITY_MODEL_PROPERTY = "assistant.utility.model";

    private UtilityChatOptionsFactory() {
    }

    public static ChatOptions.@Nullable Builder create(Environment environment) {
        var model = StringUtils.trimToNull(environment.getProperty(UTILITY_MODEL_PROPERTY));
        if (model == null) {
            return null;
        }

        var chatProvider = StringUtils.trimToEmpty(environment.getProperty("spring.ai.model.chat")).toLowerCase();
        if ("ollama".equals(chatProvider)) {
            return OllamaChatOptions.builder().model(model);
        }
        return OpenAiChatOptions.builder().model(model);
    }
}
