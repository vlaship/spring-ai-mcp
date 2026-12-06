package dev.vlaship.ai.proposal.assistant.service;

import com.fasterxml.uuid.NoArgGenerator;
import dev.vlaship.ai.proposal.assistant.dto.EmbeddingDocumentRequest;
import dev.vlaship.ai.proposal.assistant.dto.EmbeddingDocumentResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
public class EmbeddingService {

    private static final int LIST_LIMIT = 100;
    private static final List<String> PROMOTED_METADATA_KEYS = List.of("category", "riskLevel", "title");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final VectorStore vectorStore;
    private final NoArgGenerator uuidGenerator;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final String schemaName;
    private final String tableName;

    public EmbeddingService(
            VectorStore vectorStore,
            NoArgGenerator uuidGenerator,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            @Value("${spring.ai.vectorstore.pgvector.schema-name:${DB_SCHEMA:public}}") String schemaName,
            @Value("${spring.ai.vectorstore.pgvector.table-name:vector_store}") String tableName
    ) {
        this.vectorStore = vectorStore;
        this.uuidGenerator = uuidGenerator;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.schemaName = sanitizeIdentifier(schemaName);
        this.tableName = sanitizeIdentifier(tableName);
    }

    @Async
    public void embed(List<EmbeddingDocumentRequest> requests) {
        var documents = requests.stream()
                .map(this::toDocument)
                .toList();
        log.debug("Storing {} embedding documents", documents.size());

        vectorStore.add(documents);
    }

    public List<EmbeddingDocumentResponse> list() {
        var sql = "SELECT id, content, metadata FROM %s.%s ORDER BY id LIMIT ?"
                .formatted(schemaName, tableName);
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            var id = rs.getObject("id", UUID.class);
            var content = rs.getString("content");
            var metadata = parseMetadata(rs.getString("metadata"));
            return new EmbeddingDocumentResponse(
                    id,
                    titleFrom(metadata, content),
                    content,
                    metadata
            );
        }, LIST_LIMIT);
    }

    public void delete(UUID id) {
        Objects.requireNonNull(id, "id");
        var existing = jdbcTemplate.queryForList(
                "SELECT 1 FROM %s.%s WHERE id = ? LIMIT 1".formatted(schemaName, tableName),
                id
        );
        if (existing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Embedding not found: " + id);
        }
        vectorStore.delete(List.of(id.toString()));
    }

    Document toDocument(EmbeddingDocumentRequest request) {
        var metadata = new HashMap<String, Object>(MapUtils.emptyIfNull(request.metadata()));
        var contentText = contentToText(request.content(), metadata);
        promoteMetadataKeys(metadata);

        return new Document(
                uuidGenerator.generate().toString(),
                contentText,
                metadata
        );
    }

    private String contentToText(Object content, Map<String, Object> metadata) {
        if (content == null) {
            return "";
        }
        if (content instanceof Map<?, ?> map) {
            // Promote only filter/title keys; explicit request.metadata() wins via putIfAbsent.
            for (var key : PROMOTED_METADATA_KEYS) {
                var value = map.get(key);
                if (value != null) {
                    metadata.putIfAbsent(key, value);
                }
            }

            var parts = new LinkedHashMap<String, String>();
            for (var key : PROMOTED_METADATA_KEYS) {
                var text = stringValue(map.get(key));
                if (text != null) {
                    parts.put(key, text);
                }
            }
            for (var entry : map.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                var key = String.valueOf(entry.getKey());
                if (PROMOTED_METADATA_KEYS.contains(key) || parts.containsKey(key)) {
                    continue;
                }
                var text = stringValue(entry.getValue());
                if (text != null) {
                    parts.put(key, text);
                }
            }
            if (!parts.isEmpty()) {
                return parts.entrySet().stream()
                        .map(e -> e.getKey() + ": " + e.getValue())
                        .reduce((a, b) -> a + "\n" + b)
                        .orElse("");
            }
            return String.valueOf(content);
        }
        return String.valueOf(content);
    }

    private static void promoteMetadataKeys(Map<String, Object> metadata) {
        // Keep demo filter keys as strings for Filter.Expression text parsing.
        for (var key : PROMOTED_METADATA_KEYS) {
            var value = metadata.get(key);
            if (value != null) {
                metadata.put(key, String.valueOf(value));
            }
        }
    }

    private @Nullable Map<String, Object> parseMetadata(@Nullable String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, MAP_TYPE);
        } catch (Exception ex) {
            log.warn("Failed to parse embedding metadata JSON: {}", ex.getMessage());
            return Map.of("raw", raw);
        }
    }

    private static @Nullable String titleFrom(
            @Nullable Map<String, Object> metadata,
            @Nullable String content
    ) {
        if (metadata != null) {
            var title = stringValue(metadata.get("title"));
            if (title != null) {
                return title;
            }
        }
        if (StringUtils.isBlank(content)) {
            return null;
        }
        var firstLine = content.lines().findFirst().orElse(content).trim();
        return StringUtils.abbreviate(firstLine, 80);
    }

    private static @Nullable String stringValue(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        var text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    static String sanitizeIdentifier(String value) {
        var trimmed = StringUtils.trimToEmpty(value);
        if (!trimmed.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("Invalid SQL identifier: " + value);
        }
        return trimmed;
    }
}
