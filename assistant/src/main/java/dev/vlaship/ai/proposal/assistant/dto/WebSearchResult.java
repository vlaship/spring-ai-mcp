package dev.vlaship.ai.proposal.assistant.dto;

import java.util.List;

public record WebSearchResult(
        String query,
        List<WebSearchHit> hits
) {

    public WebSearchResult {
        hits = hits == null ? List.of() : List.copyOf(hits);
    }
}
