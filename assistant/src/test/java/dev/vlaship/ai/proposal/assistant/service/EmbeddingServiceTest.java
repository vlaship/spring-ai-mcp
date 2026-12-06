package dev.vlaship.ai.proposal.assistant.service;

import com.fasterxml.uuid.NoArgGenerator;
import dev.vlaship.ai.proposal.assistant.dto.EmbeddingDocumentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingServiceTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private NoArgGenerator uuidGenerator;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private EmbeddingService service;

    @BeforeEach
    void setUp() {
        service = new EmbeddingService(
                vectorStore,
                uuidGenerator,
                jdbcTemplate,
                JsonMapper.builder().build(),
                "assistant",
                "vector_store_small"
        );
    }

    @Test
    void toDocumentPromotesOnlyCategoryRiskLevelAndTitleAndKeepsExtraContentKeys() {
        var id = UUID.fromString("019aa524-c092-7d63-ae42-e72b6e0f735b");
        when(uuidGenerator.generate()).thenReturn(id);

        var document = service.toDocument(new EmbeddingDocumentRequest(
                Map.of(
                        "category", "Risk Policy",
                        "title", "Moderate Portfolio Guidelines",
                        "riskLevel", "moderate",
                        "description", "Balance growth and bonds.",
                        "rules", "Avoid concentrated equity bets."
                ),
                null
        ));

        assertThat(document.getId()).isEqualTo(id.toString());
        assertThat(document.getText())
                .contains("title: Moderate Portfolio Guidelines")
                .contains("description: Balance growth and bonds.")
                .contains("rules: Avoid concentrated equity bets.");
        assertThat(document.getMetadata())
                .containsEntry("category", "Risk Policy")
                .containsEntry("riskLevel", "moderate")
                .containsEntry("title", "Moderate Portfolio Guidelines")
                .doesNotContainKey("description")
                .doesNotContainKey("rules");
    }

    @Test
    void toDocumentKeepsExplicitMetadataOverContentMapPromotion() {
        var id = UUID.randomUUID();
        when(uuidGenerator.generate()).thenReturn(id);

        var document = service.toDocument(new EmbeddingDocumentRequest(
                Map.of(
                        "category", "FromContent",
                        "title", "Content Title",
                        "riskLevel", "aggressive"
                ),
                Map.of(
                        "category", "FromMetadata",
                        "title", "Metadata Title"
                )
        ));

        assertThat(document.getMetadata())
                .containsEntry("category", "FromMetadata")
                .containsEntry("title", "Metadata Title")
                .containsEntry("riskLevel", "aggressive");
    }

    @Test
    @SuppressWarnings("unchecked")
    void embedStoresDocumentsAsync() {
        var id = UUID.randomUUID();
        when(uuidGenerator.generate()).thenReturn(id);

        service.embed(List.of(new EmbeddingDocumentRequest("plain text", Map.of("category", "Guide"))));

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().getFirst().getMetadata()).containsEntry("category", "Guide");
    }

    @Test
    void deleteRemovesExistingDocument() {
        var id = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), eq(id))).thenReturn(List.of(Map.of("?column?", 1)));

        service.delete(id);

        verify(vectorStore).delete(List.of(id.toString()));
    }

    @Test
    void deleteThrowsNotFoundWhenMissing() {
        var id = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), eq(id))).thenReturn(List.of());

        assertThatThrownBy(() -> service.delete(id))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Embedding not found");
    }

    @Test
    void sanitizeIdentifierRejectsUnsafeNames() {
        assertThatThrownBy(() -> EmbeddingService.sanitizeIdentifier("vector;drop"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(EmbeddingService.sanitizeIdentifier("vector_store_small")).isEqualTo("vector_store_small");
    }

    @Test
    @SuppressWarnings("unchecked")
    void listMapsJdbcRows() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(100))).thenAnswer(invocation -> {
            RowMapper<?> mapper = invocation.getArgument(1);
            var rs = org.mockito.Mockito.mock(java.sql.ResultSet.class);
            var id = UUID.randomUUID();
            when(rs.getObject("id", UUID.class)).thenReturn(id);
            when(rs.getString("content")).thenReturn("title: Guide\ncategory: Risk Policy");
            when(rs.getString("metadata")).thenReturn("{\"title\":\"Guide\",\"category\":\"Risk Policy\"}");
            return List.of(mapper.mapRow(rs, 0));
        });

        var listed = service.list();

        assertThat(listed).hasSize(1);
        assertThat(listed.getFirst().title()).isEqualTo("Guide");
        assertThat(listed.getFirst().metadata()).containsEntry("category", "Risk Policy");
    }
}
