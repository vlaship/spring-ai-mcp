package dev.vlaship.ai.proposal.mcp.server.model;

import java.util.List;

public record Proposal(
        String id,
        String status,
        Client client,
        List<Account> accounts,
        Risk risk,
        List<Security> securities,
        Amount amount
) {}
