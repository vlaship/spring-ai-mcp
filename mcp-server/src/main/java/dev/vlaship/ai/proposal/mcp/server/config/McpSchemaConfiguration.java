package dev.vlaship.ai.proposal.mcp.server.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.regex.Pattern;

@Configuration
public class McpSchemaConfiguration {

    private static final Pattern SAFE_SCHEMA = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*");

    @Bean
    @Primary
    DataSource dataSource(
            DataSourceProperties properties,
            ObjectProvider<JdbcConnectionDetails> connectionDetails,
            Environment environment
    ) {
        var schema = environment.getProperty("MCP_DB_SCHEMA",
                environment.getProperty("spring.datasource.hikari.schema", "mcp"));
        if (!SAFE_SCHEMA.matcher(schema).matches()) {
            throw new IllegalStateException("Invalid MCP_DB_SCHEMA: " + schema);
        }
        var connection = resolveConnection(properties, connectionDetails.getIfAvailable());
        try (var jdbc = DriverManager.getConnection(connection.url(), connection.username(), connection.password());
             var statement = jdbc.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to create schema " + schema, ex);
        }
        var dataSource = properties.initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .url(connection.url())
                .username(connection.username())
                .password(connection.password())
                .driverClassName(connection.driverClassName())
                .build();
        dataSource.setSchema(schema);
        return dataSource;
    }

    static ResolvedConnection resolveConnection(
            DataSourceProperties properties,
            JdbcConnectionDetails details
    ) {
        if (details != null) {
            return new ResolvedConnection(
                    details.getJdbcUrl(),
                    details.getUsername(),
                    details.getPassword(),
                    details.getDriverClassName());
        }
        return new ResolvedConnection(
                properties.determineUrl(),
                properties.determineUsername(),
                properties.determinePassword(),
                properties.determineDriverClassName());
    }

    record ResolvedConnection(String url, String username, String password, String driverClassName) {
    }
}
