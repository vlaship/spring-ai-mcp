package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiResponsesChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpenRouterProfileConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ToolCallingAutoConfiguration.class,
                    OpenAiChatAutoConfiguration.class,
                    OpenAiResponsesChatAutoConfiguration.class,
                    OpenAiEmbeddingAutoConfiguration.class,
                    OllamaApiAutoConfiguration.class,
                    OllamaChatAutoConfiguration.class,
                    OllamaEmbeddingAutoConfiguration.class
            ))
            .withInitializer(context -> {
                var propertySources = context.getEnvironment().getPropertySources();
                loadYaml("application-openrouter", "application-openrouter.yml")
                        .forEach(propertySources::addLast);
                loadYaml("application", "application.yml")
                        .forEach(propertySources::addLast);
            })
            .withPropertyValues(
                    "DB_SCHEMA=public",
                    "DB_USER=postgres",
                    "DB_PASS=postgres",
                    "DB_HOST=localhost",
                    "DB_PORT=5432",
                    "DB_NAME=postgres"
            );

    private static List<PropertySource<?>> loadYaml(String name, String path) {
        try {
            return new YamlPropertySourceLoader().load(name, new ClassPathResource(path));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Test
    void openRouterProfileRegistersOpenAiModelsWithDefaults() {
        contextRunner
                .withPropertyValues("OPENROUTER_API_KEY=sk-or-v1-test")
                .run(context -> {
                    assertThat(context).hasSingleBean(ChatModel.class);
                    assertThat(context).getBean(ChatModel.class).isInstanceOf(OpenAiChatModel.class);
                    assertThat(context).doesNotHaveBean(OllamaChatModel.class);

                    assertThat(context).hasSingleBean(EmbeddingModel.class);
                    assertThat(context).getBean(EmbeddingModel.class).isInstanceOf(OpenAiEmbeddingModel.class);
                    assertThat(context).doesNotHaveBean(OllamaEmbeddingModel.class);

                    var commonProps = context.getBean(OpenAiCommonProperties.class);
                    assertThat(commonProps.getBaseUrl()).isEqualTo("https://openrouter.ai/api/v1");
                    assertThat(commonProps.getApiKey()).isEqualTo("sk-or-v1-test");
                    assertThat(commonProps.getCustomHeaders())
                            .containsEntry("HTTP-Referer", "http://localhost:3000")
                            .containsEntry("X-OpenRouter-Title", "Finance Proposal Assistant");

                    var chatProps = context.getBean(OpenAiChatProperties.class);
                    assertThat(chatProps.getModel()).isEqualTo("openai/gpt-4o-mini");
                    assertThat(chatProps.getTemperature()).isNull();

                    var embeddingProps = context.getBean(OpenAiEmbeddingProperties.class);
                    assertThat(embeddingProps.getModel()).isEqualTo("openai/text-embedding-3-small");

                    var env = context.getEnvironment();
                    assertThat(env.getProperty("spring.ai.vectorstore.pgvector.dimensions")).isEqualTo("1536");
                    assertThat(env.getProperty("spring.ai.vectorstore.pgvector.table-name"))
                            .isEqualTo("vector_store_large");
                    assertThat(env.getProperty("spring.ai.mcp.client.request-timeout")).isEqualTo("30s");
                });
    }

    @Test
    void openRouterProfileSupportsCustomModelAndVectorStoreOverrides() {
        contextRunner
                .withPropertyValues(
                        "OPENROUTER_API_KEY=sk-or-v1-custom",
                        "OPENROUTER_CHAT_MODEL=anthropic/claude-sonnet-4",
                        "OPENROUTER_EMBEDDING_MODEL=thenlper/gte-base",
                        "OPENROUTER_EMBEDDING_DIMENSIONS=768",
                        "OPENROUTER_VECTOR_STORE_TABLE=vector_store_small",
                        "OPENROUTER_SITE_URL=https://advisor.example.com",
                        "OPENROUTER_APP_TITLE=Advisor Portal"
                )
                .run(context -> {
                    var commonProps = context.getBean(OpenAiCommonProperties.class);
                    assertThat(commonProps.getApiKey()).isEqualTo("sk-or-v1-custom");
                    assertThat(commonProps.getCustomHeaders())
                            .containsEntry("HTTP-Referer", "https://advisor.example.com")
                            .containsEntry("X-OpenRouter-Title", "Advisor Portal");

                    var chatProps = context.getBean(OpenAiChatProperties.class);
                    assertThat(chatProps.getModel()).isEqualTo("anthropic/claude-sonnet-4");

                    var embeddingProps = context.getBean(OpenAiEmbeddingProperties.class);
                    assertThat(embeddingProps.getModel()).isEqualTo("thenlper/gte-base");

                    var env = context.getEnvironment();
                    assertThat(env.getProperty("spring.ai.vectorstore.pgvector.dimensions")).isEqualTo("768");
                    assertThat(env.getProperty("spring.ai.vectorstore.pgvector.table-name"))
                            .isEqualTo("vector_store_small");
                });
    }

    @Test
    void openRouterProfileSupportsHybridOllamaEmbeddings() {
        contextRunner
                .withPropertyValues(
                        "OPENROUTER_API_KEY=sk-or-v1-hybrid",
                        "OPENROUTER_EMBEDDING_PROVIDER=ollama",
                        "spring.ai.ollama.base-url=http://localhost:11434",
                        "spring.ai.ollama.embedding.options.model=nomic-embed-text"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ChatModel.class);
                    assertThat(context).getBean(ChatModel.class).isInstanceOf(OpenAiChatModel.class);

                    assertThat(context).hasSingleBean(EmbeddingModel.class);
                    assertThat(context).getBean(EmbeddingModel.class).isInstanceOf(OllamaEmbeddingModel.class);
                    assertThat(context).doesNotHaveBean(OpenAiEmbeddingModel.class);
                });
    }

    @Test
    void openRouterProfileKeepsSingleChatModelWhenUtilityModelIsSet() {
        contextRunner
                .withPropertyValues(
                        "OPENROUTER_API_KEY=sk-or-v1-utility",
                        "assistant.utility.model=openai/gpt-4o-mini"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ChatModel.class);
                    assertThat(context).getBean(ChatModel.class).isInstanceOf(OpenAiChatModel.class);
                    assertThat(context.getEnvironment().getProperty("assistant.utility.model"))
                            .isEqualTo("openai/gpt-4o-mini");
                });
    }
}
