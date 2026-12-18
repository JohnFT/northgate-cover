package com.northgate.simple;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** End to end over HTTP against a real PostgreSQL: login → quote → review → issue → endorse → cancel → withdraw. */
class ApiFlowTest extends PostgresTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    String adminToken;
    final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @BeforeEach
    void login() throws Exception {
        adminToken = body(call("/api/auth/login", null,
                "{\"username\":\"admin\",\"password\":\"admin-test-password\"}").andExpect(status().isOk()))
                .get("token").asString();
    }

    @Test
    void rejectsAnonymousAndBadCredentials() throws Exception {
        mvc.perform(get("/api/quotes")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        call("/api/auth/login", null, "{\"username\":\"admin\",\"password\":\"wrong\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void quoteToPolicyLifecycle() throws Exception {
        // Quote that needs review (600,000 > 500,000 threshold).
        var quote = body(call("/api/quotes", adminToken, quoteJson("Taller Flujo", "WORKSHOP", "600000", today))
                .andExpect(status().isCreated()));
        String quoteId = quote.get("id").asString();
        assertThat(quote.get("reviewStatus").asString()).isEqualTo("PENDING");
        assertThat(quote.get("annualPremium").get("amount").decimalValue()).isEqualByComparingTo("2970.00");
        assertThat(quote.get("createdByName").asString()).isEqualTo("Northgate Admin");

        call("/api/quotes/" + quoteId + "/issue", adminToken, "{\"reason\":\"Issue\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_REVIEW_REQUIRED"));

        call("/api/quotes/" + quoteId + "/approve", adminToken, "{\"reason\":\"Risk accepted\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedByName").value("Northgate Admin"))
                .andExpect(jsonPath("$.reviewReason").value("Risk accepted"));

        mvc.perform(get("/api/quotes").param("reviewStatus", "APPROVED,REJECTED")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(quoteId));

        // Issue: version 1 and the ISSUE movement.
        var issued = body(call("/api/quotes/" + quoteId + "/issue", adminToken, "{\"reason\":\"Client accepted\"}")
                .andExpect(status().isCreated()));
        String policyId = issued.get("policy").get("id").asString();
        assertThat(issued.get("policy").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(issued.get("policy").get("policyNumber").asString()).matches("POL-\\d{4}-\\d{6}");
        assertThat(issued.get("movement").get("type").asString()).isEqualTo("ISSUE");

        // Endorsement: simulation and command give the same prorated impact.
        LocalDate effective = today.plusDays(30);
        String endorse = "{\"insuredValue\":700000,\"effectiveDate\":\"" + effective + "\",\"reason\":\"Expansion\"}";
        var simulation = body(call("/api/policies/" + policyId + "/endorsements/simulations", adminToken, endorse)
                .andExpect(status().isOk()));
        assertThat(simulation.get("proposed").get("annualPremium").decimalValue()).isEqualByComparingTo("3465.00");
        assertThat(simulation.get("annualPremiumDifference").decimalValue()).isEqualByComparingTo("495.00");
        var endorsed = body(call("/api/policies/" + policyId + "/endorsements", adminToken, endorse)
                .andExpect(status().isOk()));
        assertThat(endorsed.get("movement").get("amount").get("amount").decimalValue())
                .isEqualByComparingTo(simulation.get("financialImpact").decimalValue());
        assertThat(endorsed.get("movement").get("policyVersionNumber").asInt()).isEqualTo(2);

        // Cancellation: refund of the premium in force on the effective date, negative movement.
        LocalDate cancelOn = today.plusDays(60);
        String cancel = "{\"effectiveDate\":\"" + cancelOn + "\",\"reason\":\"Business closure\"}";
        var refund = body(call("/api/policies/" + policyId + "/cancellations/simulations", adminToken, cancel)
                .andExpect(status().isOk()));
        assertThat(refund.get("annualPremium").decimalValue()).isEqualByComparingTo("3465.00");
        var cancelled = body(call("/api/policies/" + policyId + "/cancellations", adminToken, cancel)
                .andExpect(status().isOk()));
        assertThat(cancelled.get("policy").get("status").asString()).isEqualTo("CANCELLATION_SCHEDULED");
        assertThat(cancelled.get("movement").get("amount").get("amount").decimalValue())
                .isEqualByComparingTo(refund.get("refund").decimalValue().negate());

        call("/api/policies/" + policyId + "/endorsements", adminToken, endorse)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCELLATION_ALREADY_SCHEDULED"));

        // Withdraw: compensating movement and the policy is active again.
        var withdrawn = body(call("/api/policies/" + policyId + "/cancellations/withdrawal", adminToken,
                "{\"reason\":\"Client stays\"}").andExpect(status().isOk()));
        assertThat(withdrawn.get("policy").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(withdrawn.get("movement").get("type").asString()).isEqualTo("CANCELLATION_REVERSAL");
        assertThat(withdrawn.get("movement").get("amount").get("amount").decimalValue())
                .isEqualByComparingTo(refund.get("refund").decimalValue());

        mvc.perform(get("/api/policies/" + policyId + "/movements").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4));
        mvc.perform(get("/api/policies/" + policyId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.latestCancellation.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.policy.currentAnnualPremium.amount").value(2970.00));

        // Every change left its integration events in the outbox, numbered like the main backend.
        var events = jdbc.queryForList("""
                SELECT routing_key, body::json->>'aggregateVersion' AS v, body::json->>'eventSequence' AS s
                FROM outbox WHERE body::json->>'aggregateId' IN (?, ?) ORDER BY created_at, s
                """, quoteId, policyId).stream()
                .map(r -> r.get("routing_key") + "@" + r.get("v") + "." + r.get("s")).toList();
        assertThat(events).containsExactly(
                "simple.quote.quote.created@1.1",
                "simple.quote.quote.approved@2.1",
                "simple.policy.policy.issued@1.1",
                "simple.policy.premium.movements.registered@1.2",
                "simple.quote.quote.issued@3.1",
                "simple.policy.policy.endorsed@2.1",
                "simple.policy.premium.movements.registered@2.2",
                "simple.policy.cancellation.scheduled@3.1",
                "simple.policy.premium.movements.registered@3.2",
                "simple.policy.cancellation.withdrawn@4.1",
                "simple.policy.premium.movements.registered@4.2");
    }

    @Test
    void newUserMustChangeTheTemporaryPasswordAndRolesAreEnforced() throws Exception {
        var created = body(call("/api/users", adminToken, """
                {"username":"agent.flow","email":"agent.flow@example.test","firstName":"Ana","lastName":"Agent",
                 "idType":"CC","idNumber":"1010","roles":["AGENT"]}""").andExpect(status().isCreated()));
        String temporary = created.get("temporaryPassword").asString();

        String first = body(call("/api/auth/login", null,
                "{\"username\":\"agent.flow\",\"password\":\"" + temporary + "\"}").andExpect(status().isOk()))
                .get("token").asString();
        mvc.perform(get("/api/quotes").header("Authorization", "Bearer " + first))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        String agent = body(call("/api/auth/password", first,
                "{\"currentPassword\":\"" + temporary + "\",\"newPassword\":\"agent-new-password\"}")
                .andExpect(status().isOk())).get("token").asString();

        var quote = body(call("/api/quotes", agent, quoteJson("Oficina Flujo", "OFFICE", "800000", today))
                .andExpect(status().isCreated()));
        call("/api/quotes/" + quote.get("id").asString() + "/approve", agent, "{\"reason\":\"Self approval\"}")
                .andExpect(status().isForbidden());
        call("/api/users", agent, "{}").andExpect(status().isForbidden());
    }

    @Test
    void versionedRoutesFallBackToTheDefaults() throws Exception {
        // v1 overrides /markets (TestV1MarketController, test sources)...
        mvc.perform(get("/api/v1/markets").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value("v1"));
        // ...and everything else is served by the default implementation, with the same security.
        mvc.perform(get("/api/markets").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].currency").exists());
        call("/api/v1/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValue\":50000,\"currency\":\"EUR\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.premium.annualPremium").value(150.00));
        mvc.perform(get("/api/v1/quotes")).andExpect(status().isUnauthorized());
        call("/api/v1/users", adminToken, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void validationErrorsUseTheSingleErrorShape() throws Exception {
        call("/api/quotes", adminToken, quoteJson("Pequeño", "OFFICE", "5000", today))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INSURED_VALUE"));
        call("/api/quotes", adminToken, quoteJson("Lejano", "OFFICE", "50000", today.plusDays(61)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_START_DATE"));
        call("/api/quotes", adminToken, "{\"businessName\":\"\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isNotEmpty());
        call("/api/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValue\":50000000,\"currency\":\"COP\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.premium.annualPremium").value(560000.00));
    }

    private static String quoteJson(String name, String type, String value, LocalDate start) {
        return """
                {"businessName":"%s","businessIdType":"VAT","businessIdNumber":"ES12345678","businessType":"%s",
                 "insuredValue":%s,"currency":"EUR","startDate":"%s","reason":"Client request"}"""
                .formatted(name, type, value, start);
    }

    private ResultActions call(String path, String token, String body) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
