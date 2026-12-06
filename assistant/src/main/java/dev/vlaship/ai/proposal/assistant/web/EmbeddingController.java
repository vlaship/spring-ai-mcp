package dev.vlaship.ai.proposal.assistant.web;

import dev.vlaship.ai.proposal.assistant.dto.EmbeddingDocumentRequest;
import dev.vlaship.ai.proposal.assistant.dto.EmbeddingDocumentResponse;
import dev.vlaship.ai.proposal.assistant.service.EmbeddingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequiredArgsConstructor
public class EmbeddingController {

    private final EmbeddingService embeddingService;

    @PostMapping("/embeddings")
    public ResponseEntity<Void> embed(@RequestBody @Valid List<@Valid EmbeddingDocumentRequest> documents) {
        embeddingService.embed(documents);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/embeddings")
    public ResponseEntity<List<EmbeddingDocumentResponse>> list() {
        return ResponseEntity.ok(embeddingService.list());
    }

    @DeleteMapping("/embeddings/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") @NotNull UUID id) {
        embeddingService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
