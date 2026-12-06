package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class UtilityChatOptionsFactoryTest {

    @Test
    void returnsNullWhenUtilityModelBlank() {
        var env = new MockEnvironment()
                .withProperty("assistant.utility.model", "  ")
                .withProperty("spring.ai.model.chat", "ollama");

        assertThat(UtilityChatOptionsFactory.create(env)).isNull();
    }

    @Test
    void buildsOllamaOptionsWhenChatProviderIsOllama() {
        var env = new MockEnvironment()
                .withProperty("assistant.utility.model", "llama3.2:1b")
                .withProperty("spring.ai.model.chat", "ollama");

        var options = UtilityChatOptionsFactory.create(env);

        assertThat(options).isInstanceOf(OllamaChatOptions.Builder.class);
        assertThat(((OllamaChatOptions) options.build()).getModel()).isEqualTo("llama3.2:1b");
    }

    @Test
    void buildsOpenAiOptionsForNonOllamaProviders() {
        var env = new MockEnvironment()
                .withProperty("assistant.utility.model", "openai/gpt-4o-mini")
                .withProperty("spring.ai.model.chat", "openai");

        var options = UtilityChatOptionsFactory.create(env);

        assertThat(options).isInstanceOf(OpenAiChatOptions.Builder.class);
        assertThat(((OpenAiChatOptions) options.build()).getModel()).isEqualTo("openai/gpt-4o-mini");
    }
}
