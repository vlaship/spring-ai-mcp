package dev.vlaship.ai.proposal.mcp.server.repository;

import dev.vlaship.ai.proposal.mcp.server.model.Account;
import dev.vlaship.ai.proposal.mcp.server.model.Amount;
import dev.vlaship.ai.proposal.mcp.server.model.Client;
import dev.vlaship.ai.proposal.mcp.server.model.Model;
import dev.vlaship.ai.proposal.mcp.server.model.Proposal;
import dev.vlaship.ai.proposal.mcp.server.model.Risk;
import dev.vlaship.ai.proposal.mcp.server.model.Security;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ProposalRepository {

    private final JdbcClient jdbc;

    public List<Client> findClientsByFaId(String faId) {
        return jdbc.sql("""
                        SELECT id, name
                        FROM clients
                        WHERE fa_id = :faId
                        ORDER BY id
                        """)
                .param("faId", faId)
                .query((rs, rowNum) -> new Client(rs.getString("id"), rs.getString("name")))
                .list();
    }

    public Optional<Client> findClientById(String clientId) {
        return jdbc.sql("""
                        SELECT id, name
                        FROM clients
                        WHERE id = :id
                        """)
                .param("id", clientId)
                .query((rs, rowNum) -> new Client(rs.getString("id"), rs.getString("name")))
                .optional();
    }

    public List<Account> findAccountsByClientId(String clientId) {
        return jdbc.sql("""
                        SELECT id, status
                        FROM accounts
                        WHERE client_id = :clientId
                        ORDER BY id
                        """)
                .param("clientId", clientId)
                .query((rs, rowNum) -> new Account(rs.getString("id"), rs.getString("status")))
                .list();
    }

    public Optional<Account> findAccountById(String accountId) {
        return jdbc.sql("""
                        SELECT id, status
                        FROM accounts
                        WHERE id = :id
                        """)
                .param("id", accountId)
                .query((rs, rowNum) -> new Account(rs.getString("id"), rs.getString("status")))
                .optional();
    }

    public Optional<String> findAccountClientId(String accountId) {
        return jdbc.sql("""
                        SELECT client_id
                        FROM accounts
                        WHERE id = :id
                        """)
                .param("id", accountId)
                .query(String.class)
                .optional();
    }

    public List<Risk> findAllRisks() {
        return jdbc.sql("""
                        SELECT id, name
                        FROM risks
                        ORDER BY id
                        """)
                .query((rs, rowNum) -> new Risk(rs.getString("id"), rs.getString("name")))
                .list();
    }

    public Optional<Risk> findRiskById(String riskId) {
        return jdbc.sql("""
                        SELECT id, name
                        FROM risks
                        WHERE id = :id
                        """)
                .param("id", riskId)
                .query((rs, rowNum) -> new Risk(rs.getString("id"), rs.getString("name")))
                .optional();
    }

    public List<Model> findModelsByRiskId(String riskId) {
        var modelIds = jdbc.sql("""
                        SELECT id
                        FROM models
                        WHERE risk_id = :riskId
                        ORDER BY id
                        """)
                .param("riskId", riskId)
                .query(String.class)
                .list();

        var models = new ArrayList<Model>();
        for (var modelId : modelIds) {
            models.add(new Model(modelId, findSecuritiesByModelId(modelId)));
        }
        return models;
    }

    public List<String> findAllModelIds() {
        return jdbc.sql("""
                        SELECT id
                        FROM models
                        ORDER BY id
                        """)
                .query(String.class)
                .list();
    }

    public Optional<Model> findModelById(String modelId) {
        var exists = jdbc.sql("""
                        SELECT COUNT(*)
                        FROM models
                        WHERE id = :id
                        """)
                .param("id", modelId)
                .query(Long.class)
                .single();
        if (exists == null || exists == 0L) {
            return Optional.empty();
        }
        return Optional.of(new Model(modelId, findSecuritiesByModelId(modelId)));
    }

    public Optional<String> findRiskIdByModelId(String modelId) {
        return jdbc.sql("""
                        SELECT risk_id
                        FROM models
                        WHERE id = :id
                        """)
                .param("id", modelId)
                .query(String.class)
                .optional();
    }

    public List<Security> findSecuritiesByModelId(String modelId) {
        return jdbc.sql("""
                        SELECT s.id, s.ticker, s.cusip, s.isin
                        FROM model_securities ms
                        JOIN securities s ON s.id = ms.security_id
                        WHERE ms.model_id = :modelId
                        ORDER BY ms.position, s.id
                        """)
                .param("modelId", modelId)
                .query((rs, rowNum) -> new Security(
                        rs.getString("id"),
                        rs.getString("ticker"),
                        rs.getString("cusip"),
                        rs.getString("isin")))
                .list();
    }

    public Optional<Security> findSecurityById(String securityId) {
        return jdbc.sql("""
                        SELECT id, ticker, cusip, isin
                        FROM securities
                        WHERE id = :id
                        """)
                .param("id", securityId)
                .query((rs, rowNum) -> new Security(
                        rs.getString("id"),
                        rs.getString("ticker"),
                        rs.getString("cusip"),
                        rs.getString("isin")))
                .optional();
    }

    public boolean modelContainsExactSecurities(String riskId, List<String> securityIds) {
        if (securityIds == null) {
            return false;
        }
        var requestIds = securityIds.stream().filter(id -> id != null && !id.isBlank()).toList();
        if (requestIds.size() != securityIds.size()) {
            return false;
        }
        var requestSet = Set.copyOf(requestIds);
        if (requestSet.size() != requestIds.size()) {
            return false;
        }
        var models = findModelsByRiskId(riskId);
        for (var model : models) {
            var modelSecurityIds = model.securities().stream().map(Security::id).toList();
            var modelSet = Set.copyOf(modelSecurityIds);
            if (modelSet.size() == modelSecurityIds.size()
                    && modelSecurityIds.size() == requestIds.size()
                    && modelSet.equals(requestSet)) {
                return true;
            }
        }
        return false;
    }

    @Transactional
    public Proposal insertProposal(Proposal proposal) {
        jdbc.sql("""
                        INSERT INTO proposals (id, status, client_id, risk_id, currency, amount_value)
                        VALUES (:id, :status, :clientId, :riskId, :currency, :amountValue)
                        """)
                .param("id", proposal.id())
                .param("status", proposal.status())
                .param("clientId", proposal.client().id())
                .param("riskId", proposal.risk().id())
                .param("currency", proposal.amount().currency())
                .param("amountValue", proposal.amount().value())
                .update();
        insertProposalChildren(proposal);
        return proposal;
    }

    @Transactional
    public Proposal updateProposal(Proposal proposal) {
        var updated = jdbc.sql("""
                        UPDATE proposals
                        SET status = :status,
                            client_id = :clientId,
                            risk_id = :riskId,
                            currency = :currency,
                            amount_value = :amountValue,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = :id
                        """)
                .param("id", proposal.id())
                .param("status", proposal.status())
                .param("clientId", proposal.client().id())
                .param("riskId", proposal.risk().id())
                .param("currency", proposal.amount().currency())
                .param("amountValue", proposal.amount().value())
                .update();
        if (updated == 0) {
            throw new java.util.NoSuchElementException("Proposal not found: " + proposal.id());
        }
        jdbc.sql("DELETE FROM proposal_accounts WHERE proposal_id = :id")
                .param("id", proposal.id())
                .update();
        jdbc.sql("DELETE FROM proposal_securities WHERE proposal_id = :id")
                .param("id", proposal.id())
                .update();
        insertProposalChildren(proposal);
        return proposal;
    }

    public Optional<Proposal> findProposalById(String proposalId) {
        var row = jdbc.sql("""
                        SELECT p.id, p.status, p.currency, p.amount_value,
                               c.id AS client_id, c.name AS client_name,
                               r.id AS risk_id, r.name AS risk_name
                        FROM proposals p
                        JOIN clients c ON c.id = p.client_id
                        JOIN risks r ON r.id = p.risk_id
                        WHERE p.id = :id
                        """)
                .param("id", proposalId)
                .query((rs, rowNum) -> Map.<String, Object>of(
                        "id", rs.getString("id"),
                        "status", rs.getString("status"),
                        "currency", rs.getString("currency"),
                        "amountValue", rs.getBigDecimal("amount_value"),
                        "clientId", rs.getString("client_id"),
                        "clientName", rs.getString("client_name"),
                        "riskId", rs.getString("risk_id"),
                        "riskName", rs.getString("risk_name")))
                .optional();
        return row.map(this::toProposal);
    }

    public List<Proposal> findProposalsByClientId(String clientId) {
        var rows = jdbc.sql("""
                        SELECT p.id, p.status, p.currency, p.amount_value,
                               c.id AS client_id, c.name AS client_name,
                               r.id AS risk_id, r.name AS risk_name
                        FROM proposals p
                        JOIN clients c ON c.id = p.client_id
                        JOIN risks r ON r.id = p.risk_id
                        WHERE p.client_id = :clientId
                        ORDER BY p.created_at DESC, p.id
                        """)
                .param("clientId", clientId)
                .query((rs, rowNum) -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", rs.getString("id"));
                    map.put("status", rs.getString("status"));
                    map.put("currency", rs.getString("currency"));
                    map.put("amountValue", rs.getBigDecimal("amount_value"));
                    map.put("clientId", rs.getString("client_id"));
                    map.put("clientName", rs.getString("client_name"));
                    map.put("riskId", rs.getString("risk_id"));
                    map.put("riskName", rs.getString("risk_name"));
                    return map;
                })
                .list();
        return rows.stream().map(this::toProposal).toList();
    }

    private void insertProposalChildren(Proposal proposal) {
        var accounts = proposal.accounts();
        for (int i = 0; i < accounts.size(); i++) {
            jdbc.sql("""
                            INSERT INTO proposal_accounts (proposal_id, account_id, position)
                            VALUES (:proposalId, :accountId, :position)
                            """)
                    .param("proposalId", proposal.id())
                    .param("accountId", accounts.get(i).id())
                    .param("position", i)
                    .update();
        }
        var securities = proposal.securities();
        for (int i = 0; i < securities.size(); i++) {
            ensureSecurityExists(securities.get(i));
            jdbc.sql("""
                            INSERT INTO proposal_securities (proposal_id, security_id, position)
                            VALUES (:proposalId, :securityId, :position)
                            """)
                    .param("proposalId", proposal.id())
                    .param("securityId", securities.get(i).id())
                    .param("position", i)
                    .update();
        }
    }

    private void ensureSecurityExists(Security security) {
        var existing = findSecurityById(security.id());
        if (existing.isPresent()) {
            return;
        }
        jdbc.sql("""
                        INSERT INTO securities (id, ticker, cusip, isin)
                        VALUES (:id, :ticker, :cusip, :isin)
                        """)
                .param("id", security.id())
                .param("ticker", security.ticker())
                .param("cusip", security.cusip())
                .param("isin", security.isin())
                .update();
    }

    private Proposal toProposal(Map<String, Object> row) {
        var proposalId = (String) row.get("id");
        var accounts = jdbc.sql("""
                        SELECT a.id, a.status
                        FROM proposal_accounts pa
                        JOIN accounts a ON a.id = pa.account_id
                        WHERE pa.proposal_id = :proposalId
                        ORDER BY pa.position, a.id
                        """)
                .param("proposalId", proposalId)
                .query((rs, rowNum) -> new Account(rs.getString("id"), rs.getString("status")))
                .list();
        var securities = jdbc.sql("""
                        SELECT s.id, s.ticker, s.cusip, s.isin
                        FROM proposal_securities ps
                        JOIN securities s ON s.id = ps.security_id
                        WHERE ps.proposal_id = :proposalId
                        ORDER BY ps.position, s.id
                        """)
                .param("proposalId", proposalId)
                .query((rs, rowNum) -> new Security(
                        rs.getString("id"),
                        rs.getString("ticker"),
                        rs.getString("cusip"),
                        rs.getString("isin")))
                .list();
        return new Proposal(
                proposalId,
                (String) row.get("status"),
                new Client((String) row.get("clientId"), (String) row.get("clientName")),
                accounts,
                new Risk((String) row.get("riskId"), (String) row.get("riskName")),
                securities,
                new Amount((String) row.get("currency"), (BigDecimal) row.get("amountValue"))
        );
    }

    public List<Map<String, @Nullable Object>> queryReadOnly(String sql) {
        return jdbc.sql(sql)
                .query((rs, rowNum) -> {
                    var meta = rs.getMetaData();
                    Map<String, @Nullable Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        row.put(meta.getColumnLabel(i), rs.getObject(i));
                    }
                    return row;
                })
                .list();
    }
}
