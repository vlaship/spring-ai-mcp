package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration;
import org.springframework.boot.micrometer.tracing.brave.autoconfigure.BraveAutoConfiguration;
import org.springframework.boot.micrometer.tracing.brave.autoconfigure.zipkin.ZipkinWithBraveTracingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.zipkin.autoconfigure.ZipkinAutoConfiguration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import zipkin2.reporter.brave.AsyncZipkinSpanHandler;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ObservabilityProfileConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    MicrometerTracingAutoConfiguration.class,
                    BraveAutoConfiguration.class,
                    ZipkinAutoConfiguration.class,
                    ZipkinWithBraveTracingAutoConfiguration.class
            ))
            .withInitializer(context -> {
                var propertySources = context.getEnvironment().getPropertySources();
                loadYaml("application", "application.yml").forEach(propertySources::addLast);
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
        }
        catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Test
    void defaultProfileDisablesZipkinExport() {
        contextRunner.run(context -> {
            var env = context.getEnvironment();
            assertThat(env.getProperty("management.tracing.export.zipkin.enabled")).isEqualTo("false");
            assertThat(env.getProperty("spring.ai.chat.observations.log-prompt")).isNull();
            assertThat(env.getProperty("management.tracing.sampling.probability")).isNull();
            assertThat(context).doesNotHaveBean(AsyncZipkinSpanHandler.class);
        });
    }

    @Test
    void observabilityProfileEnablesZipkinExportAndObservationContent() {
        contextRunner
                .withInitializer(context -> {
                    var propertySources = context.getEnvironment().getPropertySources();
                    loadYaml("application-observability", "application-observability.yml")
                            .forEach(propertySources::addFirst);
                })
                .withPropertyValues("spring.profiles.active=observability")
                .run(context -> {
                    var env = context.getEnvironment();
                    assertThat(env.getProperty("management.tracing.export.zipkin.enabled")).isEqualTo("true");
                    assertThat(env.getProperty("management.tracing.sampling.probability")).isEqualTo("1.0");
                    assertThat(env.getProperty("spring.ai.chat.observations.log-prompt")).isEqualTo("true");
                    assertThat(env.getProperty("spring.ai.chat.observations.log-completion")).isEqualTo("true");
                    assertThat(env.getProperty("spring.ai.tools.observations.include-content")).isEqualTo("true");
                    assertThat(context).hasSingleBean(AsyncZipkinSpanHandler.class);
                });
    }
}
