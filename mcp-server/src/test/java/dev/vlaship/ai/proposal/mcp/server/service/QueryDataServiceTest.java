package dev.vlaship.ai.proposal.mcp.server.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QueryDataServiceTest {

    @Test
    void normalizeStripsTrailingSemicolon() {
        assertThat(QueryDataService.normalize("SELECT 1;")).isEqualTo("SELECT 1");
    }

    @Test
    void normalizeRejectsMultipleStatements() {
        assertThatThrownBy(() -> QueryDataService.normalize("SELECT 1; SELECT 2"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Multiple");
    }

    @Test
    void normalizeRejectsCommentsAndQuotes() {
        assertThatThrownBy(() -> QueryDataService.normalize("SELECT * FROM v_clients --"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("comments");
        assertThatThrownBy(() -> QueryDataService.normalize("SELECT * FROM /* */ v_clients"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("comments");
        assertThatThrownBy(() -> QueryDataService.normalize("SELECT * FROM \"clients\""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quoted");
    }

    @Test
    void validateSelectOnlyRejectsNonSelectAndForbidden() {
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly("UPDATE v_clients SET name='x'"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly("SELECTION * FROM v_clients"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly("SELECT * INTO tmp FROM v_clients"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validateSelectOnlyRejectsCommaJoinsIncludingAliases() {
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly("SELECT * FROM v_clients, clients"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Comma");
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly("SELECT * FROM v_clients c, clients"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Comma");
        assertThatThrownBy(() -> QueryDataService.validateSelectOnly(
                "SELECT * FROM v_clients AS c, public.users"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Comma");
    }

    @Test
    void validateAllowedViewsRejectsBaseTables() {
        assertThatThrownBy(() -> QueryDataService.validateAllowedViews("SELECT * FROM clients"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("clients");
        assertThatThrownBy(() -> QueryDataService.validateAllowedViews(
                "SELECT * FROM v_clients JOIN clients ON true"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("clients");
    }

    @Test
    void enforceLimitWrapsAndPreservesInnerLimitOffset() {
        assertThat(QueryDataService.enforceLimit("SELECT * FROM v_clients LIMIT 5"))
                .isEqualTo("SELECT * FROM (SELECT * FROM v_clients LIMIT 5) AS _q LIMIT "
                        + QueryDataService.MAX_LIMIT);
        assertThat(QueryDataService.enforceLimit("SELECT * FROM v_clients LIMIT 500 OFFSET 10"))
                .isEqualTo("SELECT * FROM (SELECT * FROM v_clients LIMIT 500 OFFSET 10) AS _q LIMIT "
                        + QueryDataService.MAX_LIMIT);
        assertThat(QueryDataService.enforceLimit("SELECT * FROM v_accounts"))
                .isEqualTo("SELECT * FROM (SELECT * FROM v_accounts) AS _q LIMIT "
                        + QueryDataService.MAX_LIMIT);
    }
}
