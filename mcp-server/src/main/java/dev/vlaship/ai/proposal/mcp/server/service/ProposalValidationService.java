package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalValidationResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.SecurityRequest;
import dev.vlaship.ai.proposal.mcp.server.repository.ProposalRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProposalValidationService {

    private final ProposalRepository repository;

    public ProposalValidationResponse validate(CreateProposalRequest request) {
        var errors = new ArrayList<String>();
        var warnings = new ArrayList<String>();

        var amount = request.amount();
        if (amount == null || amount.currency() == null || amount.currency().isBlank()
                || amount.value() == null || amount.value().signum() <= 0) {
            errors.add("Amount must have a non-blank currency and a positive value.");
        }

        var client = request.client();
        if (client == null || client.id() == null || client.id().isBlank()) {
            errors.add("Client id is required.");
            return new ProposalValidationResponse(false, List.copyOf(errors), List.copyOf(warnings));
        }

        if (repository.findClientById(client.id()).isEmpty()) {
            errors.add("Client not found: " + client.id());
        }

        var risk = request.risk();
        if (risk == null || risk.id() == null || risk.id().isBlank()) {
            errors.add("Risk id is required.");
        } else if (repository.findRiskById(risk.id()).isEmpty()) {
            errors.add("Risk not found: " + risk.id());
        }

        var accounts = request.accounts();
        if (accounts == null || accounts.isEmpty()) {
            errors.add("At least one account is required.");
        } else {
            var seenAccountIds = new HashSet<String>();
            for (AccountRequest account : accounts) {
                if (account == null || account.id() == null || account.id().isBlank()) {
                    errors.add("Account id must not be blank.");
                    continue;
                }
                if (!seenAccountIds.add(account.id())) {
                    errors.add("Duplicate account id: " + account.id() + ".");
                    continue;
                }
                var stored = repository.findAccountById(account.id());
                if (stored.isEmpty()) {
                    errors.add("Account not found: " + account.id());
                    continue;
                }
                var owner = repository.findAccountClientId(account.id()).orElse("");
                if (!client.id().equals(owner)) {
                    errors.add("Account " + account.id() + " does not belong to client " + client.id() + ".");
                }
                if ("CLOSED".equalsIgnoreCase(stored.get().status())) {
                    errors.add("Account " + account.id() + " is CLOSED.");
                }
            }
        }

        var securities = request.securities();
        if (securities == null || securities.isEmpty()) {
            errors.add("At least one security is required.");
        } else {
            var seenSecurityIds = new HashSet<String>();
            var securityIds = new ArrayList<String>();
            for (SecurityRequest security : securities) {
                if (security == null || security.id() == null || security.id().isBlank()) {
                    errors.add("Security id must not be blank.");
                    continue;
                }
                if (!seenSecurityIds.add(security.id())) {
                    errors.add("Duplicate security id: " + security.id() + ".");
                    continue;
                }
                securityIds.add(security.id());
            }
            if (securityIds.size() == 1) {
                warnings.add("Concentration: proposal uses a single security.");
            }
            if (risk != null && risk.id() != null && !risk.id().isBlank() && !securityIds.isEmpty()) {
                if (!repository.modelContainsExactSecurities(risk.id(), securityIds)) {
                    warnings.add("Securities do not match any model for risk " + risk.id() + ".");
                }
            }
        }

        var valid = errors.isEmpty();
        log.info("validateProposal valid={} errors={} warnings={}", valid, errors.size(), warnings.size());
        return new ProposalValidationResponse(valid, List.copyOf(errors), List.copyOf(warnings));
    }
}
