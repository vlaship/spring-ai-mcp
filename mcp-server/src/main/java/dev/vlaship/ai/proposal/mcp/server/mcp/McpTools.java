package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.AmountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.FaIdRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.McpToolResult;
import dev.vlaship.ai.proposal.mcp.server.dto.MetricsResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ModelResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalValidationResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.QueryDataResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.UpdateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.service.MetricsService;
import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import dev.vlaship.ai.proposal.mcp.server.service.ProposalValidationService;
import dev.vlaship.ai.proposal.mcp.server.service.QueryDataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;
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
    private final ProposalValidationService validationService;
    private final MetricsService metricsService;
    private final QueryDataService queryDataService;

    @McpTool(description = """
            Step 1 of proposal creation: retrieve clients assigned to a financial advisor.
            Call this first when the advisor provides a 4-character FA ID or asks to list their clients.
            Returns McpToolResult with a list of clients (id and name) or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Get clients by FA ID",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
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
            Returns McpToolResult with client accounts or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Get accounts by client",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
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
            Returns McpToolResult with risk profiles or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Get risks by client",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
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
            Returns McpToolResult with investment models or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Get models by risk",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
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
            Validate a proposal draft before createProposal or updateProposal.
            Checks closed accounts, ownership, risk existence, amount, and concentration.
            Returns McpToolResult with valid flag plus errors and warnings.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Validate proposal",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<ProposalValidationResponse> validateProposal(
            @McpToolParam(description = "Proposal request to validate (same shape as createProposal).")
            @Nullable CreateProposalRequest request
    ) {
        log.debug("MCP Tool called: validateProposal with request={}", request);
        if (request == null) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal request must not be null.",
                    "Provide client, accounts, risk, securities, and amount."
            );
        }
        return execute(() -> validationService.validate(request));
    }

    @McpTool(description = """
            Calculate deterministic portfolio yield, volatility, and expected income in Java.
            Pass securities and amount. Do not invent numbers in free text; use this tool.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Calculate metrics",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<MetricsResponse> calculateMetrics(
            @McpToolParam(description = "Non-empty list of securities with id, ticker, cusip, isin.")
            @Nullable List<SecurityRequest> securities,
            @McpToolParam(description = "Amount with non-blank currency and positive value.")
            @Nullable AmountRequest amount
    ) {
        log.debug("MCP Tool called: calculateMetrics securities={} amount={}", securities, amount);
        if (securities == null || securities.isEmpty()) {
            return McpToolResult.fail(
                    "INVALID_METRICS_REQUEST",
                    "Securities must not be empty.",
                    "Pass securities from getModelsByRisk."
            );
        }
        if (amount == null || isBlank(amount.currency()) || amount.value() == null || amount.value().signum() <= 0) {
            return McpToolResult.fail(
                    "INVALID_METRICS_REQUEST",
                    "Amount must have a non-blank currency and a positive value.",
                    "Ask the advisor for currency and a positive amount."
            );
        }
        return execute(() -> metricsService.calculate(securities, amount));
    }

    @McpTool(description = """
            Run a read-only SELECT over views v_clients, v_accounts, or v_proposals.
            Only SELECT is allowed. A LIMIT of at most 100 is enforced.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Query read-only SQL views",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<QueryDataResponse> queryData(
            @McpToolParam(description = "SELECT statement against v_clients, v_accounts, or v_proposals.")
            @Nullable String sqlQuery
    ) {
        log.debug("MCP Tool called: queryData sqlQuery={}", sqlQuery);
        if (sqlQuery == null || sqlQuery.isBlank()) {
            return McpToolResult.fail(
                    "INVALID_SQL",
                    "sqlQuery must not be blank.",
                    "Provide a SELECT against v_clients, v_accounts, or v_proposals."
            );
        }
        try {
            return McpToolResult.ok(queryDataService.query(sqlQuery));
        } catch (IllegalArgumentException ex) {
            return McpToolResult.fail(
                    "INVALID_SQL",
                    ex.getMessage(),
                    "Use a single SELECT on v_clients, v_accounts, or v_proposals with LIMIT <= 100."
            );
        } catch (RuntimeException ex) {
            log.error("queryData failed", ex);
            return McpToolResult.fail(
                    "TOOL_EXECUTION_ERROR",
                    "Failed to execute read-only query.",
                    "Simplify the SELECT or inform the advisor that queryData is unavailable."
            );
        }
    }

    @McpTool(description = """
            Retrieve one persisted proposal by id.
            Returns McpToolResult with the proposal or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Get proposal by id",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<ProposalResponse> getProposal(
            @McpToolParam(description = "Proposal id, e.g. 'P-…'.")
            @Nullable String id
    ) {
        log.debug("MCP Tool called: getProposal id={}", id);
        if (isBlank(id)) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_ID",
                    "Proposal id must not be blank.",
                    "Pass a proposal id returned by createProposal or listProposals."
            );
        }
        return execute(() -> service.getProposal(id.trim()));
    }

    @McpTool(description = """
            List persisted proposals for a client id.
            Returns McpToolResult with proposals or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "List proposals by client",
                    readOnlyHint = true,
                    destructiveHint = false,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<List<ProposalResponse>> listProposals(
            @McpToolParam(description = "Client id, e.g. 'C-FA01-1'.")
            @Nullable String clientId
    ) {
        log.debug("MCP Tool called: listProposals clientId={}", clientId);
        if (isBlank(clientId)) {
            return McpToolResult.fail(
                    "INVALID_CLIENT",
                    "Client id must not be blank.",
                    INVALID_CLIENT_HINT
            );
        }
        return execute(() -> service.listProposals(clientId.trim()));
    }

    @McpTool(description = """
            Step 5 (final) of proposal creation: create an investment proposal for a client.
            Call validateProposal first. Requires explicit human confirmation before execution.
            Returns McpToolResult with the created proposal or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Create proposal",
                    readOnlyHint = false,
                    destructiveHint = false,
                    idempotentHint = false,
                    openWorldHint = false
            ))
    public McpToolResult<ProposalResponse> createProposal(
            @McpToolParam(description = "Required proposal request with valid client, non-empty accounts, valid risk, non-empty securities, and amount (non-blank currency e.g. 'USD' and positive value > 0).")
            @Nullable CreateProposalRequest request
    ) {
        log.debug("MCP Tool called: createProposal with request={}", request);
        var validationError = validateWriteRequest(request);
        if (validationError != null) {
            return validationError;
        }
        return execute(() -> service.createProposal(request));
    }

    @McpTool(description = """
            Update an existing persisted proposal by id.
            Call validateProposal first. Requires explicit human confirmation before execution.
            Returns McpToolResult with the updated proposal or a structured error.""",
            annotations = @McpTool.McpAnnotations(
                    title = "Update proposal",
                    readOnlyHint = false,
                    destructiveHint = true,
                    idempotentHint = true,
                    openWorldHint = false
            ))
    public McpToolResult<ProposalResponse> updateProposal(
            @McpToolParam(description = "Update request with proposal id plus client, accounts, risk, securities, and amount.")
            @Nullable UpdateProposalRequest request
    ) {
        log.debug("MCP Tool called: updateProposal with request={}", request);
        if (request == null || isBlank(request.id())) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Update request must include a non-blank proposal id.",
                    "Call getProposal or listProposals first."
            );
        }
        var asCreate = new CreateProposalRequest(
                request.client(), request.accounts(), request.risk(), request.securities(), request.amount());
        var validationError = validateWriteRequest(asCreate);
        if (validationError != null) {
            return validationError;
        }
        return execute(() -> service.updateProposal(request));
    }

    private @Nullable McpToolResult<ProposalResponse> validateWriteRequest(@Nullable CreateProposalRequest request) {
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
        var seenAccounts = new java.util.HashSet<String>();
        for (var account : request.accounts()) {
            if (account == null || isBlank(account.id())) {
                return McpToolResult.fail(
                        "INVALID_PROPOSAL_REQUEST",
                        "Proposal accounts must include non-blank ids.",
                        "Call getAccountsByClient first and select at least one account."
                );
            }
            if (!seenAccounts.add(account.id())) {
                return McpToolResult.fail(
                        "INVALID_PROPOSAL_REQUEST",
                        "Proposal accounts must not contain duplicate ids.",
                        "Remove duplicate accounts before calling createProposal or updateProposal."
                );
            }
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
        var seenSecurities = new java.util.HashSet<String>();
        for (var security : request.securities()) {
            if (security == null || isBlank(security.id())) {
                return McpToolResult.fail(
                        "INVALID_PROPOSAL_REQUEST",
                        "Proposal securities must include non-blank ids.",
                        "Call getModelsByRisk first and pass securities from the selected model."
                );
            }
            if (!seenSecurities.add(security.id())) {
                return McpToolResult.fail(
                        "INVALID_PROPOSAL_REQUEST",
                        "Proposal securities must not contain duplicate ids.",
                        "Remove duplicate securities before calling createProposal or updateProposal."
                );
            }
        }
        var amount = request.amount();
        if (amount == null || isBlank(amount.currency()) || amount.value() == null || amount.value().signum() <= 0) {
            return McpToolResult.fail(
                    "INVALID_PROPOSAL_REQUEST",
                    "Proposal amount must have a non-blank currency and a positive value.",
                    "Ask the advisor for the investment currency (e.g. 'USD') and a positive amount greater than 0."
            );
        }
        return null;
    }

    private <T> McpToolResult<T> execute(Supplier<T> action) {
        try {
            return McpToolResult.ok(action.get());
        } catch (NoSuchElementException ex) {
            return McpToolResult.fail(
                    "NOT_FOUND",
                    ex.getMessage(),
                    "Verify the id with a list/get tool before retrying."
            );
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
