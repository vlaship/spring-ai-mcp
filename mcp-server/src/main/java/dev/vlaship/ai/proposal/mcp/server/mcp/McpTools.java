package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.FaIdRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.McpToolResult;
import dev.vlaship.ai.proposal.mcp.server.dto.ModelResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskResponse;
import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpTools {

    private static final String INVALID_CLIENT_HINT =
            "Call getClientsByFaId first and pass both non-blank client.id and client.name.";
    private static final String INVALID_RISK_HINT =
            "Call getRisksByClient first and pass both non-blank risk.id and risk.name.";

    private final ProposalService service;

    @McpTool(description = """
            Step 1 of proposal creation: retrieve clients assigned to a financial advisor.
            Call this first when the advisor provides a 4-character FA ID or asks to list their clients.
            Returns McpToolResult with a list of clients (id and name) or a structured error.""")
    public McpToolResult<List<ClientResponse>> getClientsByFaId(
            @McpToolParam(description = "Required 4-character financial advisor ID, e.g. 'FA01'.")
            @Nullable String faId
    ) {
        log.debug("MCP Tool called: getClientsByFaId with faId={}", faId);
        if (faId == null || faId.isBlank() || faId.trim().length() != 4) {
            return McpToolResult.fail(
                    "INVALID_FA_ID",
                    "FA ID must be exactly 4 non-blank characters.",
                    "Pass a 4-character advisor ID such as 'FA01'."
            );
        }
        var normalizedFaId = faId.trim();
        return execute(() -> service.getClientsByFaId(new FaIdRequest(normalizedFaId)));
    }

    @McpTool(description = """
            Step 2 of proposal creation: list all accounts and statuses (OPEN/CLOSED) for a client.
            Call this after getClientsByFaId once the client is identified.
            Returns McpToolResult with client accounts or a structured error.""")
    public McpToolResult<List<AccountResponse>> getAccountsByClient(
            @McpToolParam(description = "Required client object with non-blank id (e.g. 'C-FA01-1') and name (e.g. 'Client One').")
            @Nullable ClientRequest client
    ) {
        log.debug("MCP Tool called: getAccountsByClient with client={}", client);
        if (!isValidClient(client)) {
            return McpToolResult.fail(
                    "INVALID_CLIENT",
                    "Client must include non-blank id and name.",
                    INVALID_CLIENT_HINT
            );
        }
        return execute(() -> service.getAccountsByClient(client));
    }

    @McpTool(description = """
            Step 3 of proposal creation: list available risk profiles for a client.
            Call this after identifying the client to see eligible risk tolerances (e.g. Conservative, Moderate, Aggressive).
            Returns McpToolResult with risk profiles or a structured error.""")
    public McpToolResult<List<RiskResponse>> getRisksByClient(
            @McpToolParam(description = "Required client object with non-blank id (e.g. 'C-FA01-1') and name (e.g. 'Client One').")
            @Nullable ClientRequest client
    ) {
        log.debug("MCP Tool called: getRisksByClient with client={}", client);
        if (!isValidClient(client)) {
            return McpToolResult.fail(
                    "INVALID_CLIENT",
                    "Client must include non-blank id and name.",
                    INVALID_CLIENT_HINT
            );
        }
        return execute(() -> service.getRisksByClient(client));
    }

    @McpTool(description = """
            Step 4 of proposal creation: list investment models and their securities for a selected risk profile.
            Call this after getRisksByClient once the risk profile is chosen.
            Returns McpToolResult with investment models or a structured error.""")
    public McpToolResult<List<ModelResponse>> getModelsByRisk(
            @McpToolParam(description = "Required risk object with non-blank id (e.g. 'R2') and name (e.g. 'Moderate').")
            @Nullable RiskRequest risk
    ) {
        log.debug("MCP Tool called: getModelsByRisk with risk={}", risk);
        if (!isValidRisk(risk)) {
            return McpToolResult.fail(
                    "INVALID_RISK",
                    "Risk must include non-blank id and name.",
                    INVALID_RISK_HINT
            );
        }
        return execute(() -> service.getModelsByRisk(risk));
    }

    @McpTool(description = """
            Step 5 (final) of proposal creation: create an investment proposal for a client.
            Call this only after gathering client, at least one account, risk profile, securities from a model, and a positive investment amount.
            Requires explicit human confirmation before execution. Returns McpToolResult with the created proposal or a structured error.""")
    public McpToolResult<ProposalResponse> createProposal(
            @McpToolParam(description = "Required proposal request with valid client, non-empty accounts, valid risk, non-empty securities, and amount (non-blank currency e.g. 'USD' and positive value > 0).")
            @Nullable CreateProposalRequest request
    ) {
        log.debug("MCP Tool called: createProposal with request={}", request);
        if (request == null) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal request must not be null.",
                    "Provide client, accounts, risk, securities, and amount before calling createProposal."
            );
        }
        if (!isValidClient(request.client())) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal client must include non-blank id and name.",
                    INVALID_CLIENT_HINT
            );
        }
        if (request.accounts() == null || request.accounts().isEmpty()) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal must include at least one account.",
                    "Call getAccountsByClient first and select at least one account."
            );
        }
        if (!isValidRisk(request.risk())) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal risk must include non-blank id and name.",
                    INVALID_RISK_HINT
            );
        }
        if (request.securities() == null || request.securities().isEmpty()) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal must include at least one security.",
                    "Call getModelsByRisk first and pass securities from the selected model."
            );
        }
        var amount = request.amount();
        if (amount == null || isBlank(amount.currency()) || amount.value() == null || amount.value().signum() <= 0) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal amount must have a non-blank currency and a positive value.",
                    "Ask the advisor for the investment currency (e.g. 'USD') and a positive amount greater than 0."
            );
        }
        return execute(() -> service.createProposal(request));
    }

    private <T> McpToolResult<T> execute(Supplier<T> action) {
        try {
            return McpToolResult.ok(action.get());
        } catch (RuntimeException ex) {
            log.error("MCP tool execution failed", ex);
            return McpToolResult.fail(
                    "TOOL_EXECUTION_ERROR",
                    "Proposal service failed to process the request.",
                    "Verify input arguments or inform the advisor that the proposal service is unavailable."
            );
        }
    }

    private static boolean isValidClient(@Nullable ClientRequest client) {
        return client != null && !isBlank(client.id()) && !isBlank(client.name());
    }

    private static boolean isValidRisk(@Nullable RiskRequest risk) {
        return risk != null && !isBlank(risk.id()) && !isBlank(risk.name());
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }
}
