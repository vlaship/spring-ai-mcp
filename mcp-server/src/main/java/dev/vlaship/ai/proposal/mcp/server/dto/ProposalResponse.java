package dev.vlaship.ai.proposal.mcp.server.dto;

import java.util.List;

public record ProposalResponse(
        String id,
        String status,
        ClientResponse client,
        List<AccountResponse> accounts,
        RiskResponse risk,
        List<SecurityResponse> securities,
        AmountResponse amount
) {
}
