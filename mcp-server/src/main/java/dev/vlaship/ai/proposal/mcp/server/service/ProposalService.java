package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.AccountResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ClientResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.CreateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.FaIdRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.ModelResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.ProposalResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskRequest;
import dev.vlaship.ai.proposal.mcp.server.dto.RiskResponse;
import dev.vlaship.ai.proposal.mcp.server.dto.UpdateProposalRequest;
import dev.vlaship.ai.proposal.mcp.server.mapper.ProposalMapper;
import dev.vlaship.ai.proposal.mcp.server.model.Proposal;
import dev.vlaship.ai.proposal.mcp.server.repository.ProposalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProposalService {

    private final ProposalRepository repository;
    private final ProposalMapper mapper;

    public List<ClientResponse> getClientsByFaId(FaIdRequest req) {
        log.debug("getClientsByFaId faId={}", req.faId());
        var clients = repository.findClientsByFaId(req.faId());
        log.info("getClientsByFaId results={} for faId={}", clients.size(), req.faId());
        return clients.stream().map(mapper::toResponse).toList();
    }

    public List<AccountResponse> getAccountsByClient(ClientRequest clientReq) {
        log.debug("getAccountsByClient clientReq={}", clientReq);
        ensureClientExists(clientReq.id());
        var accounts = repository.findAccountsByClientId(clientReq.id());
        log.info("getAccountsByClient results={} for clientId={}", accounts.size(), clientReq.id());
        return accounts.stream().map(mapper::toResponse).toList();
    }

    public List<RiskResponse> getRisksByClient(ClientRequest clientReq) {
        log.debug("getRisksByClient clientReq={}", clientReq);
        ensureClientExists(clientReq.id());
        var risks = repository.findAllRisks();
        log.info("getRisksByClient results={} for clientId={}", risks.size(), clientReq.id());
        return risks.stream().map(mapper::toResponse).toList();
    }

    public List<ModelResponse> getModelsByRisk(RiskRequest riskReq) {
        log.debug("getModelsByRisk riskReq={}", riskReq);
        ensureRiskExists(riskReq.id());
        var models = repository.findModelsByRiskId(riskReq.id());
        log.info("getModelsByRisk results={} for riskId={}", models.size(), riskReq.id());
        return models.stream().map(mapper::toResponse).toList();
    }

    public List<String> listModelIds() {
        return repository.findAllModelIds();
    }

    public ModelResponse getModelById(String modelId) {
        return repository.findModelById(modelId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new NoSuchElementException("Model not found: " + modelId));
    }

    public String getRiskIdByModelId(String modelId) {
        return repository.findRiskIdByModelId(modelId)
                .orElseThrow(() -> new NoSuchElementException("Model not found: " + modelId));
    }

    @Transactional
    public ProposalResponse createProposal(CreateProposalRequest req) {
        log.debug("createProposal req={}", req);
        var proposal = toProposal("P-" + UUID.randomUUID(), "CREATED", req);
        var saved = repository.insertProposal(proposal);
        log.info("createProposal created id={}", saved.id());
        return mapper.toResponse(saved);
    }

    public ProposalResponse getProposal(String id) {
        return repository.findProposalById(id)
                .map(mapper::toResponse)
                .orElseThrow(() -> new NoSuchElementException("Proposal not found: " + id));
    }

    public List<ProposalResponse> listProposals(String clientId) {
        ensureClientExists(clientId);
        return repository.findProposalsByClientId(clientId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Transactional
    public ProposalResponse updateProposal(UpdateProposalRequest req) {
        log.debug("updateProposal req={}", req);
        if (repository.findProposalById(req.id()).isEmpty()) {
            throw new NoSuchElementException("Proposal not found: " + req.id());
        }
        var proposal = toProposal(req.id(), "UPDATED", req);
        var saved = repository.updateProposal(proposal);
        log.info("updateProposal updated id={}", saved.id());
        return mapper.toResponse(saved);
    }

    private Proposal toProposal(String id, String status, CreateProposalRequest req) {
        ensureClientExists(req.client().id());
        ensureRiskExists(req.risk().id());
        for (var account : req.accounts()) {
            repository.findAccountById(account.id())
                    .orElseThrow(() -> new NoSuchElementException("Account not found: " + account.id()));
        }
        var client = mapper.toModel(req.client());
        var risk = mapper.toModel(req.risk());
        var amount = mapper.toModel(req.amount());
        var accounts = req.accounts().stream().map(mapper::toModel).toList();
        var securities = req.securities().stream().map(mapper::toModel).toList();
        return new Proposal(id, status, client, accounts, risk, securities, amount);
    }

    private Proposal toProposal(String id, String status, UpdateProposalRequest req) {
        return toProposal(id, status, new CreateProposalRequest(
                req.client(), req.accounts(), req.risk(), req.securities(), req.amount()));
    }

    private void ensureClientExists(String clientId) {
        repository.findClientById(clientId)
                .orElseThrow(() -> new NoSuchElementException("Client not found: " + clientId));
    }

    private void ensureRiskExists(String riskId) {
        repository.findRiskById(riskId)
                .orElseThrow(() -> new NoSuchElementException("Risk not found: " + riskId));
    }
}
