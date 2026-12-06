package dev.vlaship.ai.proposal.mcp.server.service;

import dev.vlaship.ai.proposal.mcp.server.dto.QueryDataResponse;
import dev.vlaship.ai.proposal.mcp.server.repository.ProposalRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class QueryDataService {

    static final int MAX_LIMIT = 100;

    private static final Pattern SELECT_START = Pattern.compile("(?i)^select\\s+");
    private static final Pattern FORBIDDEN = Pattern.compile(
            "(?i)\\b(insert|update|delete|drop|alter|truncate|create|grant|revoke|copy|call|execute|merge|into|for\\s+update|for\\s+share)\\b");
    private static final Pattern COMMENTS = Pattern.compile("(--|/\\*|\\*/)");
    private static final Pattern QUOTED_IDENT = Pattern.compile("\"");
    private static final Pattern FROM_JOIN = Pattern.compile(
            "(?i)\\b(?:from|join)\\s+([a-zA-Z_][\\w.]*)");
    private static final Pattern FROM_CLAUSE_END = Pattern.compile(
            "(?i)\\b(where|group\\s+by|having|order\\s+by|limit|offset|fetch|union|intersect|except)\\b");

    private final ProposalRepository repository;
    private final Set<String> allowedViews;

    public QueryDataService(
            ProposalRepository repository,
            @Value("${MCP_DB_SCHEMA:mcp}") String schema
    ) {
        this.repository = repository;
        var schemaName = schema == null || schema.isBlank() ? "mcp" : schema.trim().toLowerCase(Locale.ROOT);
        this.allowedViews = Set.of(
                "v_clients", "v_accounts", "v_proposals",
                schemaName + ".v_clients", schemaName + ".v_accounts", schemaName + ".v_proposals"
        );
    }

    @Transactional(readOnly = true, timeout = 5)
    public QueryDataResponse query(String sqlQuery) {
        var normalized = normalize(sqlQuery);
        validateSelectOnly(normalized);
        validateAllowedViews(normalized, allowedViews);
        var limited = enforceLimit(normalized);
        log.info("queryData executing guarded SQL: {}", limited);
        var rows = repository.queryReadOnly(limited);
        return new QueryDataResponse(rows, rows.size());
    }

    static String normalize(String sqlQuery) {
        if (sqlQuery == null || sqlQuery.isBlank()) {
            throw new IllegalArgumentException("sqlQuery must not be blank");
        }
        var trimmed = sqlQuery.trim();
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        if (trimmed.contains(";")) {
            throw new IllegalArgumentException("Multiple SQL statements are not allowed");
        }
        if (COMMENTS.matcher(trimmed).find()) {
            throw new IllegalArgumentException("SQL comments are not allowed");
        }
        if (QUOTED_IDENT.matcher(trimmed).find()) {
            throw new IllegalArgumentException("Quoted identifiers are not allowed");
        }
        return trimmed;
    }

    static void validateSelectOnly(String sql) {
        if (!SELECT_START.matcher(sql).find()) {
            throw new IllegalArgumentException("Only SELECT queries are allowed");
        }
        if (FORBIDDEN.matcher(sql).find()) {
            throw new IllegalArgumentException("Query contains a forbidden keyword");
        }
        rejectCommaJoinsInFrom(sql);
    }

    static void rejectCommaJoinsInFrom(String sql) {
        var lower = sql.toLowerCase(Locale.ROOT);
        var fromIdx = indexOfKeyword(lower, "from", 0);
        while (fromIdx >= 0) {
            var start = fromIdx + 4;
            while (start < sql.length() && Character.isWhitespace(sql.charAt(start))) {
                start++;
            }
            var end = findFromClauseEnd(lower, start);
            var depth = 0;
            for (int i = start; i < end; i++) {
                char c = sql.charAt(i);
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth = Math.max(0, depth - 1);
                } else if (c == ',' && depth == 0) {
                    throw new IllegalArgumentException("Comma joins in FROM are not allowed");
                }
            }
            fromIdx = indexOfKeyword(lower, "from", end);
        }
    }

    private static int findFromClauseEnd(String lower, int start) {
        var matcher = FROM_CLAUSE_END.matcher(lower);
        if (matcher.find(start)) {
            return matcher.start();
        }
        return lower.length();
    }

    private static int indexOfKeyword(String lower, String keyword, int fromIndex) {
        var matcher = Pattern.compile("\\b" + Pattern.quote(keyword) + "\\b").matcher(lower);
        if (matcher.find(Math.max(0, fromIndex))) {
            return matcher.start();
        }
        return -1;
    }

    static void validateAllowedViews(String sql, Set<String> allowedViews) {
        var matcher = FROM_JOIN.matcher(sql);
        var found = false;
        var seen = new HashSet<String>();
        while (matcher.find()) {
            found = true;
            var relation = matcher.group(1).toLowerCase(Locale.ROOT);
            seen.add(relation);
            if (!allowedViews.contains(relation)) {
                throw new IllegalArgumentException(
                        "Query may only use views v_clients, v_accounts, v_proposals. Rejected: " + relation);
            }
        }
        if (!found || seen.isEmpty()) {
            throw new IllegalArgumentException("Query must reference an allowed view");
        }
    }

    /** Package-visible for unit tests with default schema mcp. */
    static void validateAllowedViews(String sql) {
        validateAllowedViews(sql, Set.of(
                "v_clients", "v_accounts", "v_proposals",
                "mcp.v_clients", "mcp.v_accounts", "mcp.v_proposals"));
    }

    static String enforceLimit(String sql) {
        // Keep caller LIMIT/OFFSET inside the subquery; outer LIMIT caps at MAX_LIMIT.
        return "SELECT * FROM (" + sql + ") AS _q LIMIT " + MAX_LIMIT;
    }
}
