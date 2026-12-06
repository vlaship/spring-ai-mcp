package dev.vlaship.ai.proposal.assistant.service;

import com.fasterxml.uuid.Generators;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class EmbeddingServiceWiringTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class)
            .withPropertyValues(
                    "spring.ai.vectorstore.pgvector.schema-name=assistant",
                    "spring.ai.vectorstore.pgvector.table-name=vector_store_small"
            );

    @Test
    void wiresWithJackson3ObjectMapperBean() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(EmbeddingService.class);
            assertThat(context).hasSingleBean(tools.jackson.databind.ObjectMapper.class);
            assertThat(context).doesNotHaveBean(com.fasterxml.jackson.databind.ObjectMapper.class);
        });
    }

    @Configuration
    static class TestConfig {

        @Bean
        VectorStore vectorStore() {
            return mock(VectorStore.class);
        }

        @Bean
        JdbcTemplate jdbcTemplate() {
            return mock(JdbcTemplate.class);
        }

        @Bean
        EmbeddingService embeddingService(
                VectorStore vectorStore,
                JdbcTemplate jdbcTemplate,
                tools.jackson.databind.ObjectMapper objectMapper
        ) {
            return new EmbeddingService(
                    vectorStore,
                    Generators.timeBasedEpochGenerator(),
                    jdbcTemplate,
                    objectMapper,
                    "assistant",
                    "vector_store_small"
            );
        }
    }
}
