package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.model.openai.autoconfigure.OpenAiAudioTranscriptionAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiAudioTranscriptionProperties;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TranscriptionProfileConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenAiAudioTranscriptionAutoConfiguration.class))
            .withPropertyValues("spring.ai.openai.api-key=sk-test");

    private static List<PropertySource<?>> loadYaml(String name, String path) {
        try {
            return new YamlPropertySourceLoader().load(name, new ClassPathResource(path));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Test
    void baseApplicationYamlDisablesTranscriptionModel() {
        contextRunner
                .withInitializer(context -> loadYaml("application", "application.yml")
                        .forEach(context.getEnvironment().getPropertySources()::addLast))
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("spring.ai.model.audio.transcription"))
                            .isEqualTo("none");
                    assertThat(context).doesNotHaveBean(TranscriptionModel.class);
                });
    }

    @Test
    void openAiProfileEnablesTranscriptionModel() {
        contextRunner
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    loadYaml("application", "application.yml").forEach(sources::addLast);
                    loadYaml("application-openai", "application-openai.yml").forEach(sources::addFirst);
                })
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("spring.ai.model.audio.transcription"))
                            .isEqualTo("openai");
                    assertThat(context).hasSingleBean(TranscriptionModel.class);
                    assertThat(context).hasSingleBean(OpenAiAudioTranscriptionProperties.class);
                });
    }

    @Test
    void openRouterProfileKeepsTranscriptionDisabled() {
        contextRunner
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    loadYaml("application", "application.yml").forEach(sources::addLast);
                    loadYaml("application-openrouter", "application-openrouter.yml").forEach(sources::addFirst);
                })
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("spring.ai.model.audio.transcription"))
                            .isEqualTo("none");
                    assertThat(context).doesNotHaveBean(TranscriptionModel.class);
                });
    }
}
