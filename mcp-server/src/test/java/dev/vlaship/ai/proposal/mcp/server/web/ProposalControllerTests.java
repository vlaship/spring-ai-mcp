package dev.vlaship.ai.proposal.mcp.server.web;

import dev.vlaship.ai.proposal.mcp.server.support.PostgresTestcontainers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIf("dev.vlaship.ai.proposal.mcp.server.support.PostgresTestcontainers#dockerAvailable")
@SpringBootTest
class ProposalControllerTests extends PostgresTestcontainers {

    private static final String CREATE_BODY = """
            {
              "client": {"id": "C-FA01-1", "name": "Client One"},
              "accounts": [{"id": "C-FA01-1-A1", "status": "OPEN"}],
              "risk": {"id": "R2", "name": "Moderate"},
              "securities": [{"id": "S1", "ticker": "AAPL", "cusip": "037833100", "isin": "US0378331005"}],
              "amount": {"currency": "USD", "value": 50000.00}
            }
            """;

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void validFaIdReturnsClients() throws Exception {
        mockMvc.perform(get("/api/clients").param("faId", "FA01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("C-FA01-1"));
    }

    @Test
    void shortFaIdReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/clients").param("faId", "FA1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankFaIdReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/clients").param("faId", " "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void proposalCrudEndpointsRoundTrip() throws Exception {
        var createResult = mockMvc.perform(post("/api/proposals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();

        var createdJson = createResult.getResponse().getContentAsString();
        var idStart = createdJson.indexOf("\"id\":\"") + 6;
        var idEnd = createdJson.indexOf('"', idStart);
        var createdId = createdJson.substring(idStart, idEnd);

        mockMvc.perform(get("/api/proposals").param("clientId", "C-FA01-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(createdId)));

        mockMvc.perform(get("/api/proposals/{id}", createdId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId));

        var updateBody = """
                {
                  "id": "%s",
                  "client": {"id": "C-FA01-1", "name": "Client One"},
                  "accounts": [{"id": "C-FA01-1-A1", "status": "OPEN"}],
                  "risk": {"id": "R2", "name": "Moderate"},
                  "securities": [
                    {"id": "S1", "ticker": "AAPL", "cusip": "037833100", "isin": "US0378331005"},
                    {"id": "S2", "ticker": "MSFT", "cusip": "594918104", "isin": "US5949181045"}
                  ],
                  "amount": {"currency": "USD", "value": 60000.00}
                }
                """.formatted(createdId);

        mockMvc.perform(put("/api/proposals/{id}", createdId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UPDATED"))
                .andExpect(jsonPath("$.amount.value").value(60000.00));
    }
}
