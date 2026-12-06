package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.dto.InvestmentPreferencesForm;
import dev.vlaship.ai.proposal.mcp.server.dto.InvestmentPreferencesResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.McpToolResult;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalSummaryResponse;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class McpProtocolTools {

    private static final String DEFAULT_CURRENCY = "USD";
    private static final int DEFAULT_HORIZON_YEARS = 5;

    @McpTool(
            description = """
                    Collect investment currency and horizon years.
                    When values are missing and the client supports elicitation, ask the client.
                    Returns McpToolResult with currency and horizonYears.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Collect investment preferences",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            )
    )
    public McpToolResult<InvestmentPreferencesResponse> collectInvestmentPreferences(
            McpSyncRequestContext context,
            @McpToolParam(description = "Optional ISO currency, e.g. USD.", required = false)
            @Nullable String currency,
            @McpToolParam(description = "Optional investment horizon in whole years.", required = false)
            @Nullable Integer horizonYears
    ) {
        log.debug("MCP Tool collectInvestmentPreferences currency={} horizonYears={}", currency, horizonYears);
        var resolvedCurrency = blankToNull(currency);
        Integer resolvedHorizon = (horizonYears != null && horizonYears > 0) ? horizonYears : null;

        if ((resolvedCurrency == null || resolvedHorizon == null) && context.elicitEnabled()) {
            try {
                var elicitResult = context.elicit(
                        spec -> spec.message("Provide investment currency and horizon in years."),
                        InvestmentPreferencesForm.class
                );
                if (elicitResult.action() == McpSchema.ElicitResult.Action.ACCEPT
                        && elicitResult.structuredContent() != null) {
                    var form = elicitResult.structuredContent();
                    if (resolvedCurrency == null) {
                        resolvedCurrency = blankToNull(form.currency());
                    }
                    if (resolvedHorizon == null) {
                        var elicitedHorizon = form.horizonYears();
                        if (elicitedHorizon != null && elicitedHorizon > 0) {
                            resolvedHorizon = elicitedHorizon;
                        }
                    }
                }
            } catch (RuntimeException ex) {
                log.error("collectInvestmentPreferences elicitation failed", ex);
            }
        }

        if (resolvedCurrency == null) {
            resolvedCurrency = DEFAULT_CURRENCY;
        }
        if (resolvedHorizon == null || resolvedHorizon <= 0) {
            resolvedHorizon = DEFAULT_HORIZON_YEARS;
        }

        return McpToolResult.ok(new InvestmentPreferencesResponse(resolvedCurrency.trim().toUpperCase(), resolvedHorizon));
    }

    @McpTool(
            description = """
                    Draft a short client-friendly proposal rationale via MCP sampling.
                    Pass a proposal outline. Requires a client that supports sampling.
                    Returns McpToolResult with the generated summary text.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Generate proposal summary",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            )
    )
    public McpToolResult<ProposalSummaryResponse> generateProposalSummary(
            McpSyncRequestContext context,
            @McpToolParam(description = "Proposal outline with client, risk, model, and amount.")
            @Nullable String proposalOutline
    ) {
        log.debug("MCP Tool generateProposalSummary outlinePresent={}", proposalOutline != null);
        if (proposalOutline == null || proposalOutline.isBlank()) {
            return McpToolResult.fail(
                    "INVALID_OUTLINE",
                    "proposalOutline must not be blank.",
                    "Pass a short outline of the proposal to summarize."
            );
        }
        if (!context.sampleEnabled()) {
            return McpToolResult.fail(
                    "SAMPLING_UNAVAILABLE",
                    "The connected MCP client does not support sampling.",
                    "Use a client with @McpSampling handlers, or draft the summary in chat without this tool."
            );
        }

        try {
            var sample = context.sample("""
                    Draft a short client-friendly rationale for this investment proposal outline.
                    Keep it under 120 words. Do not invent numbers.
                    
                    Outline:
                    %s
                    """.formatted(proposalOutline.trim()));
            var text = contentText(sample);
            if (text == null || text.isBlank()) {
                return McpToolResult.fail(
                        "SAMPLING_EMPTY",
                        "Sampling returned an empty summary.",
                        "Retry generateProposalSummary or draft the rationale in chat."
                );
            }
            return McpToolResult.ok(new ProposalSummaryResponse(text.trim()));
        } catch (RuntimeException ex) {
            log.error("generateProposalSummary sampling failed", ex);
            return McpToolResult.fail(
                    "SAMPLING_ERROR",
                    "Sampling failed while drafting the summary.",
                    "Retry later or draft the rationale in chat without this tool."
            );
        }
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static @Nullable String contentText(McpSchema.CreateMessageResult sample) {
        if (sample.content() == null) {
            return null;
        }
        if (sample.content() instanceof McpSchema.TextContent textContent) {
            return textContent.text();
        }
        return sample.content().toString();
    }
}
