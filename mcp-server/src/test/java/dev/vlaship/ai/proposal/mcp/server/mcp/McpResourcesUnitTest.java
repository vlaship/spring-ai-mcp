package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.dto.ModelResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityResponse;
import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.annotation.provider.resource.SyncMcpResourceProvider;

import java.util.List;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpResourcesUnitTest {

    @Mock
    private ProposalService proposalService;

    private McpResources resources;

    @BeforeEach
    void setUp() {
        resources = new McpResources(proposalService);
    }

    @Test
    void modelFactSheetReturnsKnownModel() {
        when(proposalService.getModelById("R2-M1")).thenReturn(new ModelResponse(
                "R2-M1",
                List.of(new SecurityResponse("S1", "AAA", "cusip", "isin"))
        ));
        when(proposalService.getRiskIdByModelId("R2-M1")).thenReturn("R2");

        var sheet = resources.modelFactSheet("R2-M1");

        assertThat(sheet).contains("R2-M1").contains("Risk id: R2").contains("AAA");
    }

    @Test
    void modelFactSheetHandlesUnknownAndBlankIds() {
        when(proposalService.getModelById("NOPE")).thenThrow(new NoSuchElementException("missing"));

        assertThat(resources.modelFactSheet("NOPE")).contains("Unknown model id: NOPE");
        assertThat(resources.modelFactSheet("  ")).isEqualTo("Model id is required.");
        assertThat(resources.modelFactSheet(null)).isEqualTo("Model id is required.");
    }

    @Test
    void suitabilityGuidelinesAreStatic() {
        assertThat(resources.suitabilityGuidelines()).contains("validateProposal");
    }

    @Test
    void syncResourceProviderRegistersAnnotatedResources() {
        var provider = new SyncMcpResourceProvider(List.of(resources));

        assertThat(provider.getResourceSpecifications()).isNotEmpty();
        assertThat(provider.getResourceTemplateSpecifications()).isNotEmpty();
    }
}
