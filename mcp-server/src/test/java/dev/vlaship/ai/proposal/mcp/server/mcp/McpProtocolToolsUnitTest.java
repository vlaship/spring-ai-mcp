package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.dto.InvestmentPreferencesForm;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.ai.mcp.annotation.context.StructuredElicitResult;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpProtocolToolsUnitTest {

    @Mock
    private McpSyncRequestContext context;

    private McpProtocolTools tools;

    @BeforeEach
    void setUp() {
        tools = new McpProtocolTools();
    }

    @Test
    void collectPreferencesUsesDefaultsWhenElicitationDisabled() {
        when(context.elicitEnabled()).thenReturn(false);

        var result = tools.collectInvestmentPreferences(context, null, null);

        assertThat(result.success()).isTrue();
        assertThat(result.data().currency()).isEqualTo("USD");
        assertThat(result.data().horizonYears()).isEqualTo(5);
        verify(context, never()).elicit(any(), eq(InvestmentPreferencesForm.class));
    }

    @Test
    void collectPreferencesNormalizesNonPositiveHorizonAndAcceptsElicitation() {
        when(context.elicitEnabled()).thenReturn(true);
        when(context.elicit(any(), eq(InvestmentPreferencesForm.class))).thenReturn(
                new StructuredElicitResult<>(
                        McpSchema.ElicitResult.Action.ACCEPT,
                        new InvestmentPreferencesForm("eur", 7),
                        null
                )
        );

        var result = tools.collectInvestmentPreferences(context, "  ", 0);

        assertThat(result.success()).isTrue();
        assertThat(result.data().currency()).isEqualTo("EUR");
        assertThat(result.data().horizonYears()).isEqualTo(7);
    }

    @Test
    void collectPreferencesFallsBackWhenElicitationDeclinesOrErrors() {
        when(context.elicitEnabled()).thenReturn(true);
        when(context.elicit(any(), eq(InvestmentPreferencesForm.class))).thenReturn(
                new StructuredElicitResult<>(McpSchema.ElicitResult.Action.DECLINE, null, null)
        );

        var declined = tools.collectInvestmentPreferences(context, null, null);
        assertThat(declined.data().currency()).isEqualTo("USD");
        assertThat(declined.data().horizonYears()).isEqualTo(5);

        when(context.elicit(any(), eq(InvestmentPreferencesForm.class)))
                .thenThrow(new RuntimeException("transport down"));

        var errored = tools.collectInvestmentPreferences(context, null, null);
        assertThat(errored.success()).isTrue();
        assertThat(errored.data().horizonYears()).isEqualTo(5);
    }

    @Test
    void generateProposalSummaryCoversSamplingPaths() {
        when(context.sampleEnabled()).thenReturn(false);
        var unavailable = tools.generateProposalSummary(context, "outline");
        assertThat(unavailable.error().code()).isEqualTo("SAMPLING_UNAVAILABLE");

        assertThat(tools.generateProposalSummary(context, "  ").error().code()).isEqualTo("INVALID_OUTLINE");

        when(context.sampleEnabled()).thenReturn(true);
        when(context.sample(anyString())).thenReturn(
                McpSchema.CreateMessageResult.builder()
                        .role(McpSchema.Role.ASSISTANT)
                        .message("A short rationale.")
                        .model("test")
                        .build()
        );
        var ok = tools.generateProposalSummary(context, "Moderate 50k");
        assertThat(ok.success()).isTrue();
        assertThat(ok.data().summary()).contains("short rationale");

        when(context.sample(anyString())).thenReturn(
                McpSchema.CreateMessageResult.builder()
                        .role(McpSchema.Role.ASSISTANT)
                        .message("   ")
                        .model("test")
                        .build()
        );
        assertThat(tools.generateProposalSummary(context, "outline").error().code()).isEqualTo("SAMPLING_EMPTY");

        when(context.sample(anyString())).thenThrow(new RuntimeException("boom"));
        assertThat(tools.generateProposalSummary(context, "outline").error().code()).isEqualTo("SAMPLING_ERROR");
    }

    @Test
    void protocolToolsCarryReadOnlyHints() {
        assertThat(annotationFor("collectInvestmentPreferences").readOnlyHint()).isTrue();
        assertThat(annotationFor("generateProposalSummary").readOnlyHint()).isTrue();
        assertThat(annotationFor("generateProposalSummary").destructiveHint()).isFalse();
    }

    private static McpTool.McpAnnotations annotationFor(String methodName) {
        Method method = Arrays.stream(McpProtocolTools.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        return method.getAnnotation(McpTool.class).annotations();
    }
}
