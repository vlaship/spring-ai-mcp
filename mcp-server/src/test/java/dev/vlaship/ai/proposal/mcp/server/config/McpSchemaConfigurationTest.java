package dev.vlaship.ai.proposal.mcp.server.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class McpSchemaConfigurationTest {

    @Test
    void resolveConnectionPrefersJdbcConnectionDetails() {
        var properties = new DataSourceProperties();
        properties.setUrl("jdbc:postgresql://localhost:5432/fallback");
        properties.setUsername("fallback-user");
        properties.setPassword("fallback-pass");

        var details = mock(JdbcConnectionDetails.class);
        when(details.getJdbcUrl()).thenReturn("jdbc:postgresql://tc:5432/postgres");
        when(details.getUsername()).thenReturn("tc-user");
        when(details.getPassword()).thenReturn("tc-pass");
        when(details.getDriverClassName()).thenReturn("org.postgresql.Driver");

        var resolved = McpSchemaConfiguration.resolveConnection(properties, details);

        assertThat(resolved.url()).isEqualTo("jdbc:postgresql://tc:5432/postgres");
        assertThat(resolved.username()).isEqualTo("tc-user");
        assertThat(resolved.password()).isEqualTo("tc-pass");
        assertThat(resolved.driverClassName()).isEqualTo("org.postgresql.Driver");
    }

    @Test
    void resolveConnectionFallsBackToDataSourceProperties() {
        var properties = new DataSourceProperties();
        properties.setUrl("jdbc:postgresql://localhost:5432/postgres");
        properties.setUsername("postgres");
        properties.setPassword("secret");
        properties.setDriverClassName("org.postgresql.Driver");

        var resolved = McpSchemaConfiguration.resolveConnection(properties, null);

        assertThat(resolved.url()).isEqualTo("jdbc:postgresql://localhost:5432/postgres");
        assertThat(resolved.username()).isEqualTo("postgres");
        assertThat(resolved.password()).isEqualTo("secret");
        assertThat(resolved.driverClassName()).isEqualTo("org.postgresql.Driver");
    }
}
