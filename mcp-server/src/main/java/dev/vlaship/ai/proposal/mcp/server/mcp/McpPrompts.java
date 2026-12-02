package dev.vlaship.ai.proposal.mcp.server.mcp;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@NullMarked
public class McpPrompts {

    @McpPrompt(
            name = "get-client-accounts",
            description = "Get all accounts for a specific client. Use this prompt to retrieve client information and their associated accounts."
    )
    public String getClientAccountsPrompt(
            @McpArg(name = "faId", description = "4-character Financial Advisor ID", required = true) String faId,
            @McpArg(name = "clientName", description = "Client name to search for", required = false) @Nullable String clientName
    ) {
        log.debug("MCP Prompt called: get-client-accounts faId={} clientName={}", faId, clientName);

        if (StringUtils.isBlank(clientName)) {
            return """
                    Get all clients for Financial Advisor ID: %s
                    Show all accounts with balances and types for the first client in the list.
                    """.formatted(faId);
        }

        return """
                Get all clients for Financial Advisor ID: %s
                Then find the client named "%s" and show all their accounts with balances and types.
                """.formatted(faId, clientName);
    }

    @McpPrompt(
            name = "create-investment-proposal",
            description = "Create a complete investment proposal for a client including risk assessment and model selection."
    )
    public String createInvestmentProposalPrompt(
            @McpArg(name = "faId", description = "4-character Financial Advisor ID", required = true) String faId,
            @McpArg(name = "clientName", description = "Client name", required = true) String clientName,
            @McpArg(name = "investmentAmount", description = "Investment amount in USD", required = true) String investmentAmount
    ) {
        log.debug("MCP Prompt called: create-investment-proposal faId={} clientName={} amount={}",
                faId, clientName, investmentAmount);

        return """
                Create an investment proposal for the following:
                - Financial Advisor ID: %s
                - Client Name: %s
                - Investment Amount: $%s

                Please follow these steps:
                1. Get the clients for FA ID %s
                2. Find the client matching the name "%s"
                3. Get the client's accounts
                4. Get risk profiles for the client
                5. Select an appropriate risk profile
                6. Get investment models for the selected risk profile
                7. Create a proposal with appropriate securities from the model

                Provide a summary of the proposal created including:
                - Client information
                - Selected accounts
                - Risk profile chosen
                - Investment allocation
                - Total investment amount
                """.formatted(faId, clientName, investmentAmount, faId, clientName);
    }

    @McpPrompt(
            name = "analyze-client-risk",
            description = "Analyze available risk profiles and investment models for a client."
    )
    public String analyzeClientRiskPrompt(
            @McpArg(name = "faId", description = "4-character Financial Advisor ID", required = true) String faId,
            @McpArg(name = "clientName", description = "Client name", required = true) String clientName
    ) {
        log.debug("MCP Prompt called: analyze-client-risk faId={} clientName={}", faId, clientName);

        return """
                Analyze risk profiles and investment options for:
                - Financial Advisor ID: %s
                - Client Name: %s

                Steps:
                1. Get all clients for FA ID %s
                2. Find the client named "%s"
                3. Get all available risk profiles for this client
                4. For each risk profile, get the available investment models
                5. Provide a summary comparing the different risk profiles and their associated investment models

                Include in your analysis:
                - Risk profile names and characteristics
                - Investment models available for each risk level
                - Recommendations based on the client's situation
                """.formatted(faId, clientName, faId, clientName);
    }

    @McpPrompt(
            name = "list-all-clients",
            description = "List all clients for a Financial Advisor with their basic information."
    )
    public String listAllClientsPrompt(
            @McpArg(name = "faId", description = "4-character Financial Advisor ID", required = true) String faId
    ) {
        log.debug("MCP Prompt called: list-all-clients faId={}", faId);

        return """
                Get all clients for Financial Advisor ID: %s

                For each client, provide:
                - Client ID
                - Client Name
                - Number of accounts (if available)

                Format the output as a clear, organized list.
                """.formatted(faId);
    }
}
