package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.stereotype.Service;

import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpResources {

    static final String SUITABILITY_GUIDELINES = """
            Suitability guidelines for investment proposals:
            1. Match the client's risk profile before selecting a model.
            2. Prefer OPEN accounts owned by the selected client.
            3. Keep concentration within model securities; do not invent tickers.
            4. Call validateProposal before createProposal or updateProposal.
            5. Use calculateMetrics for yield and volatility; do not invent numbers.
            """;

    private final ProposalService service;

    @McpResource(
            uri = "proposal://models/{modelId}",
            name = "model-fact-sheet",
            title = "Model portfolio fact sheet",
            description = "Fact sheet for a model portfolio id such as R2-M1.",
            mimeType = "text/plain"
    )
    public String modelFactSheet(String modelId) {
        log.debug("MCP Resource proposal://models/{} ", modelId);
        if (modelId == null || modelId.isBlank()) {
            return "Model id is required.";
        }
        try {
            var model = service.getModelById(modelId.trim());
            var riskId = service.getRiskIdByModelId(model.id());
            var securities = model.securities().stream()
                    .map(s -> "- %s (%s)".formatted(s.ticker(), s.id()))
                    .collect(Collectors.joining("\n"));
            return """
                    Model fact sheet
                    Model id: %s
                    Risk id: %s
                    Securities:
                    %s
                    """.formatted(model.id(), riskId, securities.isBlank() ? "- (none)" : securities);
        } catch (NoSuchElementException ex) {
            return "Unknown model id: " + modelId.trim();
        }
    }

    @McpResource(
            uri = "proposal://guidelines/suitability",
            name = "suitability-guidelines",
            title = "Suitability guidelines",
            description = "Static suitability rules for proposal creation.",
            mimeType = "text/plain"
    )
    public String suitabilityGuidelines() {
        log.debug("MCP Resource proposal://guidelines/suitability");
        return SUITABILITY_GUIDELINES;
    }
}
