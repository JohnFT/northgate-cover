package com.northgate.simple;

import static com.northgate.simple.support.OpenApiContract.assertArrayOf;
import static com.northgate.simple.support.OpenApiContract.assertMatches;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End to end over HTTP against a real PostgreSQL, with the main backend's
 * contract: every answer is checked against its OpenAPI schema.
 */
class ApiFlowTest extends PostgresTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JdbcTemplate jdbc;

    String adminToken;
    final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    record Session(String accessToken, Cookie refresh, JsonNode body) {
    }

    @BeforeEach
    void login() throws Exception {
        adminToken = login("admin", ADMIN_PASSWORD).accessToken();
    }

    @Test
    void sessionUsesTheRefreshCookieAndCsrfLikeTheMainBackend() throws Exception {
        // Cookie endpoints need the XSRF-TOKEN cookie echoed in the header.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        mvc.perform(withCsrf(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));

        var session = login("admin", ADMIN_PASSWORD);
        assertMatches(session.body(), "LoginResponse");
        assertThat(session.body().get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(session.refresh().isHttpOnly()).isTrue();
        assertThat(session.refresh().getPath()).isEqualTo("/api/auth");

        var refreshed = mvc.perform(withCsrf(post("/api/auth/refresh")).cookie(session.refresh()))
                .andExpect(status().isOk()).andReturn().getResponse();
        var body = json.readTree(refreshed.getContentAsString());
        assertMatches(body, "RefreshTokenResponse");
        assertThat(body.get("sessionExpiresAt").asString()).isEqualTo(session.body().get("sessionExpiresAt").asString());
        assertThat(refreshed.getCookie("northgate_refresh").getValue()).isNotBlank();

        // A refresh token is not an access token, and refresh needs its cookie.
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + session.refresh().getValue()))
                .andExpect(status().isUnauthorized());
        mvc.perform(withCsrf(post("/api/auth/refresh"))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        var me = body(mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + session.accessToken()))
                .andExpect(status().isOk()));
        assertMatches(me, "CurrentUserResponse");
        assertThat(me.get("fullName").asString()).isEqualTo("Northgate Admin");
        assertThat(me.get("permissions").toString()).contains("PROJECTION_ADMINISTER");

        var logout = mvc.perform(withCsrf(post("/api/auth/logout")).cookie(session.refresh()))
                .andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(logout.getCookie("northgate_refresh").getMaxAge()).isZero();
    }

    @Test
    void quoteToPolicyLifecycle() throws Exception {
        // Quote that needs review (600,000 > 500,000 threshold).
        var created = body(call("/api/quotes", adminToken, quoteJson("Taller Flujo", "WORKSHOP", "600000", today))
                .andExpect(status().isCreated()));
        assertMatches(created, "CreateQuoteResponse");
        String quoteId = created.get("quoteId").asString();
        var quote = read("/api/quotes/" + quoteId, "QuoteView");
        assertThat(quote.get("reviewStatus").asString()).isEqualTo("PENDING");
        assertThat(quote.get("manualReviewRequired").asBoolean()).isTrue();
        assertThat(quote.get("annualPremium").get("amount").decimalValue()).isEqualByComparingTo("2970.00");
        assertThat(quote.get("createdByName").asString()).isEqualTo("Northgate Admin");

        call("/api/quotes/" + quoteId + "/issue", adminToken, "{\"reason\":\"Issue\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_REVIEW_REQUIRED"));

        var approved = body(call("/api/quotes/" + quoteId + "/approve", adminToken, "{\"reason\":\"Risk accepted\"}")
                .andExpect(status().isOk()));
        assertMatches(approved, "ApproveQuoteResponse");
        assertThat(approved.get("aggregateVersion").asLong()).isEqualTo(2);
        quote = read("/api/quotes/" + quoteId, "QuoteView");
        assertThat(quote.get("reviewedByName").asString()).isEqualTo("Northgate Admin");
        assertThat(quote.get("reviewReason").asString()).isEqualTo("Risk accepted");

        var history = read("/api/quotes?reviewStatus=APPROVED&reviewStatus=REJECTED", "PageResponseQuoteView");
        assertThat(history.get("content").get(0).get("quoteId").asString()).isEqualTo(quoteId);
        var ready = read("/api/quotes?readyToIssue=true&businessIdNumber=ES12345678", "PageResponseQuoteView");
        assertThat(ready.get("content").toString()).contains(quoteId);

        // Issue: version 1 and the ISSUE movement.
        var issued = body(call("/api/quotes/" + quoteId + "/issue", adminToken, "{\"reason\":\"Client accepted\"}")
                .andExpect(status().isCreated()));
        assertMatches(issued, "IssuePolicyResponse");
        String policyId = issued.get("policyId").asString();
        var policy = read("/api/policies/" + policyId, "PolicyDetails");
        assertThat(policy.get("summary").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(policy.get("summary").get("policyNumber").asString()).matches("POL-\\d{4}-\\d{6}");
        assertThat(read("/api/quotes/" + quoteId, "QuoteView").get("status").asString()).isEqualTo("ISSUED");

        // Endorsement: simulation and command give the same prorated impact.
        LocalDate effective = today.plusDays(30);
        String preview = "{\"insuredValue\":700000,\"effectiveDate\":\"" + effective + "\"}";
        var simulation = body(call("/api/policies/" + policyId + "/endorsements/simulation", adminToken, preview)
                .andExpect(status().isOk()));
        assertMatches(simulation, "Simulation");
        assertThat(simulation.get("newAnnualPremium").decimalValue()).isEqualByComparingTo("3465.00");
        assertThat(simulation.get("annualPremiumDifference").decimalValue()).isEqualByComparingTo("495.00");
        String endorse = "{\"insuredValue\":700000,\"effectiveDate\":\"" + effective + "\",\"reason\":\"Expansion\"}";
        var endorsed = body(call("/api/policies/" + policyId + "/endorsements", adminToken, endorse)
                .andExpect(status().isCreated()));
        assertMatches(endorsed, "EndorsePolicyResponse");
        assertThat(endorsed.get("financialImpact").decimalValue())
                .isEqualByComparingTo(simulation.get("financialImpact").decimalValue());
        assertThat(endorsed.get("policyVersionNumber").asInt()).isEqualTo(2);
        // One pending endorsement at a time: version 2 is scheduled, so another one is rejected.
        call("/api/policies/" + policyId + "/endorsements/simulation", adminToken,
                "{\"insuredValue\":650000,\"effectiveDate\":\"" + today.plusDays(10) + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENDORSEMENT_ALREADY_SCHEDULED"));

        // Cancellation: refund of the premium in force on the effective date, negative movement.
        LocalDate cancelOn = today.plusDays(60);
        var refund = body(call("/api/policies/" + policyId + "/cancel/simulation", adminToken,
                "{\"effectiveDate\":\"" + cancelOn + "\"}").andExpect(status().isOk()));
        assertMatches(refund, "CancellationSimulation");
        assertThat(refund.get("annualPremium").decimalValue()).isEqualByComparingTo("3465.00");
        var cancelled = body(call("/api/policies/" + policyId + "/cancel", adminToken,
                "{\"effectiveDate\":\"" + cancelOn + "\",\"reason\":\"Business closure\"}")
                .andExpect(status().isOk()));
        assertMatches(cancelled, "CancelPolicyResponse");
        assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLATION_SCHEDULED");
        assertThat(cancelled.get("refund").decimalValue()).isEqualByComparingTo(refund.get("refund").decimalValue());
        assertThat(cancelled.get("financialImpact").decimalValue())
                .isEqualByComparingTo(refund.get("refund").decimalValue().negate());

        call("/api/policies/" + policyId + "/endorsements", adminToken, endorse)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCELLATION_ALREADY_SCHEDULED"));

        // Withdraw: compensating movement and the policy is active again.
        var withdrawn = body(call("/api/policies/" + policyId + "/cancellation/withdraw", adminToken,
                "{\"reason\":\"Client stays\"}").andExpect(status().isOk()));
        assertMatches(withdrawn, "WithdrawCancellationResponse");
        assertThat(withdrawn.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(withdrawn.get("reversalAmount").decimalValue())
                .isEqualByComparingTo(refund.get("refund").decimalValue());

        var movements = read("/api/policies/" + policyId + "/movements", "PageResponsePremiumMovement");
        assertThat(movements.get("totalElements").asInt()).isEqualTo(4);
        assertThat(movements.get("content").get(1).get("aggregateVersion").asLong()).isEqualTo(2);

        var details = read("/api/policies/" + policyId, "PolicyDetails");
        assertThat(details.get("versions").size()).isEqualTo(2);
        assertThat(details.get("versions").get(1).get("previousVersionNumber").asLong()).isEqualTo(1);
        assertThat(details.get("latestCancellation").get("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(details.get("summary").get("currentAnnualPremium").get("amount").decimalValue())
                .isEqualByComparingTo("2970.00");
        assertThat(details.get("summary").get("netPremium").get("amount").decimalValue())
                .isEqualByComparingTo(endorsed.get("financialImpact").decimalValue().add(new java.math.BigDecimal("2970.00")));
        var later = read("/api/policies/" + policyId + "?asOf=" + effective, "PolicyDetails");
        assertThat(later.get("summary").get("currentVersionNumber").asLong()).isEqualTo(2);
        var listed = read("/api/policies?quoteId=" + quoteId + "&businessType=WORKSHOP", "PageResponsePolicySummary");
        assertThat(listed.get("totalElements").asInt()).isEqualTo(1);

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

        // Withdraw the pending endorsement: version 2 never takes effect and its premium change is reversed.
        call("/api/policies/" + policyId + "/endorsements/1/withdraw", adminToken, "{\"reason\":\"Mistake\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENDORSEMENT_NOT_PENDING"));
        var annulled = body(call("/api/policies/" + policyId + "/endorsements/2/withdraw", adminToken,
                "{\"reason\":\"Entered by mistake\"}").andExpect(status().isOk()));
        assertMatches(annulled, "WithdrawEndorsementResponse");
        assertThat(annulled.get("financialImpact").decimalValue())
                .isEqualByComparingTo(endorsed.get("financialImpact").decimalValue().negate());
        var afterWithdrawal = read("/api/policies/" + policyId + "?asOf=" + effective, "PolicyDetails");
        assertThat(afterWithdrawal.get("summary").get("currentVersionNumber").asLong()).isEqualTo(1);
        assertThat(afterWithdrawal.get("versions").get(1).get("withdrawalReason").asString()).isEqualTo("Entered by mistake");
        assertThat(afterWithdrawal.get("summary").get("netPremium").get("amount").decimalValue()).isEqualByComparingTo("2970.00");
        var ledger = read("/api/policies/" + policyId + "/movements", "PageResponsePremiumMovement");
        assertThat(ledger.get("content").valueStream().map(m -> m.get("type").asString()).toList())
                .containsExactly("ISSUE", "ENDORSEMENT", "ENDORSEMENT_REVERSAL", "CANCELLATION", "CANCELLATION_REVERSAL");
    }

    @Test
    void newUserSignsInWithTheIdNumberAndPermissionsAreEnforced() throws Exception {
        var created = body(call("/api/users", adminToken, """
                {"username":"agent.flow","email":"agent.flow@example.test","firstName":"Ana","lastName":"Agent",
                 "idType":"CC","idNumber":"10102020","roles":["AGENT"]}""").andExpect(status().isCreated()));
        assertMatches(created, "CreateUserResponse");

        var first = login("agent.flow", "10102020");
        assertThat(first.body().get("passwordChangeRequired").asBoolean()).isTrue();
        mvc.perform(get("/api/quotes").header("Authorization", "Bearer " + first.accessToken()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        call("/api/auth/change-password", first.accessToken(),
                "{\"currentPassword\":\"10102020\",\"newPassword\":\"short\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_POLICY_VIOLATION"));
        call("/api/auth/change-password", first.accessToken(),
                "{\"currentPassword\":\"10102020\",\"newPassword\":\"agent-new-password\"}")
                .andExpect(status().isNoContent());

        var agent = login("agent.flow", "agent-new-password");
        assertThat(agent.body().get("passwordChangeRequired").asBoolean()).isFalse();
        var quote = body(call("/api/quotes", agent.accessToken(), quoteJson("Oficina Flujo", "OFFICE", "800000", today))
                .andExpect(status().isCreated()));
        call("/api/quotes/" + quote.get("quoteId").asString() + "/approve", agent.accessToken(),
                "{\"reason\":\"Self approval\"}").andExpect(status().isForbidden());
        call("/api/users", agent.accessToken(), "{}").andExpect(status().isForbidden());
        mvc.perform(get("/api/roles").header("Authorization", "Bearer " + agent.accessToken()))
                .andExpect(status().isForbidden());

        var roles = body(mvc.perform(get("/api/roles").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()));
        assertArrayOf(roles, "RoleResponse");
        assertThat(roles.size()).isEqualTo(3);
    }

    @Test
    void temporaryPasswordIsIssuedForTheBffWithItsServiceKey() throws Exception {
        call("/api/users", adminToken, """
                {"username":"reset.flow","email":"reset.flow@example.test","firstName":"Rita","lastName":"Reset",
                 "idType":"CE","idNumber":"20203030","roles":["RISK_ANALYST"]}""").andExpect(status().isCreated());
        String request = "{\"login\":\"reset.flow@example.test\",\"temporaryPassword\":\"Temp-Pass-123\"}";

        mvc.perform(post("/api/auth/temporary-password").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_SERVICE_KEY"));
        var recipient = body(temporaryPassword(request).andExpect(status().isOk()));
        assertMatches(recipient, "TemporaryPasswordRecipientResponse");
        assertThat(recipient.get("firstName").asString()).isEqualTo("Rita");
        // One emailed password per reissue interval; unknown logins look the same.
        temporaryPassword(request).andExpect(status().isNoContent());
        temporaryPassword("{\"login\":\"nobody\",\"temporaryPassword\":\"Temp-Pass-123\"}")
                .andExpect(status().isNoContent());

        assertThat(login("reset.flow", "Temp-Pass-123").body().get("passwordChangeRequired").asBoolean()).isTrue();
    }

    @Test
    void versionedRoutesFallBackToTheDefaults() throws Exception {
        // v1 overrides /quotes/markets (MarketV1Controller, test sources)...
        mvc.perform(get("/api/v1/quotes/markets").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value("v1"));
        // ...and everything else is served by the default implementation, with the same security.
        read("/api/quotes/markets", "Markets");
        var simulation = body(call("/api/v1/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValues\":[50000],\"currency\":\"EUR\"}")
                .andExpect(status().isOk()));
        assertMatches(simulation, "QuoteSimulation");
        assertThat(simulation.get("options").get(0).get("annualPremium").decimalValue()).isEqualByComparingTo("150.00");
        mvc.perform(get("/api/v1/quotes")).andExpect(status().isUnauthorized());
        call("/api/v1/users", adminToken, "{}").andExpect(status().isBadRequest());
        var csrf = csrfToken();
        mvc.perform(post("/api/v1/auth/login").cookie(new Cookie("XSRF-TOKEN", csrf)).header("X-XSRF-TOKEN", csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void errorsUseTheMainBackendProblemShape() throws Exception {
        var outside = body(call("/api/quotes", adminToken, quoteJson("Pequeño", "OFFICE", "5000", today))
                .andExpect(status().isBadRequest()));
        assertMatches(outside, "ProblemDetail");
        assertThat(outside.get("code").asString()).isEqualTo("INVALID_INSURED_VALUE");
        assertThat(outside.get("type").asString()).isEqualTo("urn:northgate:error:invalid-insured-value");
        call("/api/quotes", adminToken, quoteJson("Lejano", "OFFICE", "50000", today.plusDays(61)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_START_DATE"));
        var invalid = body(mvc.perform(post("/api/quotes").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + adminToken).header("X-Correlation-ID", "corr-1")
                .content("{\"businessName\":\"\"}")).andExpect(status().isBadRequest()));
        assertMatches(invalid, "ProblemDetail");
        assertThat(invalid.get("code").asString()).isEqualTo("VALIDATION_ERROR");
        assertThat(invalid.get("correlationId").asString()).isEqualTo("corr-1");
        assertThat(invalid.get("errors").get(0).has("field")).isTrue();
        call("/api/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValues\":[50000],\"currency\":\"GBP\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNSUPPORTED_CURRENCY"));
        call("/api/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValues\":[50000000],\"currency\":\"COP\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.options[0].annualPremium").value(560000.00));
    }

    @Test
    void marketsAreVersionedAndPutInForceForPeriods() throws Exception {
        var overview = read("/api/markets", "MarketsOverview");
        assertThat(overview.get("versions").size()).isGreaterThanOrEqualTo(3);
        assertThat(overview.get("periods").findValuesAsString("status")).contains("ACTIVE");

        // GBP is not offered until a version of it is in force
        call("/api/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValues\":[50000],\"currency\":\"GBP\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNSUPPORTED_CURRENCY"));
        var version = body(call("/api/markets/versions", adminToken, gbpVersion("150"))
                .andExpect(status().isCreated()));
        assertMatches(version, "MarketVersion");
        assertThat(version.get("version").asInt()).isEqualTo(1);
        var period = body(call("/api/markets/periods", adminToken,
                "{\"marketId\":\"SIMPLE_GBP\",\"version\":1}").andExpect(status().isCreated()));
        assertMatches(period, "MarketPeriod");
        assertThat(period.get("status").asString()).isEqualTo("ACTIVE");
        call("/api/quotes/simulations", adminToken,
                "{\"businessType\":\"OFFICE\",\"insuredValues\":[50000],\"currency\":\"GBP\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.marketId").value("SIMPLE_GBP"));

        // v2 from tomorrow: overlaps unless it replaces the period in force
        body(call("/api/markets/versions", adminToken, gbpVersion("175")).andExpect(status().isCreated()));
        String tomorrow = java.time.Instant.now().plus(java.time.Duration.ofDays(1)).toString();
        String next = "{\"marketId\":\"SIMPLE_GBP\",\"version\":2,\"validFrom\":\"" + tomorrow + "\"";
        call("/api/markets/periods", adminToken, next + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MARKET_ACTIVATION_OVERLAP"));
        var scheduled = body(call("/api/markets/periods", adminToken, next + ",\"replace\":true}")
                .andExpect(status().isCreated()));
        assertThat(scheduled.get("status").asString()).isEqualTo("SCHEDULED");
        mvc.perform(delete("/api/markets/periods/" + scheduled.get("activationId").asString())
                .header("Authorization", "Bearer " + adminToken)).andExpect(status().isNoContent());

        // Ending the period now takes GBP out of the offer again
        var ended = body(call("/api/markets/periods/" + period.get("activationId").asString() + "/end", adminToken,
                "{}").andExpect(status().isOk()));
        assertMatches(ended, "MarketPeriod");
        assertThat(ended.get("status").asString()).isEqualTo("ENDED");
        var markets = read("/api/quotes/markets", "Markets");
        assertThat(markets.get("markets").findValuesAsString("currency")).doesNotContain("GBP")
                .contains("EUR", "USD", "COP");
        call("/api/markets/versions", adminToken, gbpVersion("150").replace("\"currency\":\"GBP\"", "\"currency\":\"USD\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_MARKET_CONFIGURATION"));
    }

    private static String gbpVersion(String minimumPremium) {
        return """
                {"marketId":"SIMPLE_GBP","currency":"GBP","minimumInsuredValue":9000,"maximumInsuredValue":1800000,
                 "minimumPremium":%s,"riskLoadingThreshold":450000,"riskLoadingFactor":1.10,
                 "manualReviewThreshold":450000,
                 "rates":{"OFFICE":1.20,"RETAIL_SHOP":2.10,"RESTAURANT":3.40,"WORKSHOP":4.50}}""".formatted(minimumPremium);
    }

    private Session login(String username, String password) throws Exception {
        var response = mvc.perform(withCsrf(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        var body = json.readTree(response.getContentAsString());
        return new Session(body.get("accessToken").asString(), response.getCookie("northgate_refresh"), body);
    }

    private String csrfToken() throws Exception {
        return mvc.perform(get("/api/auth/csrf")).andExpect(status().isNoContent()).andReturn().getResponse()
                .getCookie("XSRF-TOKEN").getValue();
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        String token = csrfToken();
        return request.cookie(new Cookie("XSRF-TOKEN", token)).header("X-XSRF-TOKEN", token);
    }

    private ResultActions temporaryPassword(String body) throws Exception {
        return mvc.perform(post("/api/auth/temporary-password").header("X-Service-Key", SERVICE_KEY)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode read(String path, String schema) throws Exception {
        var body = body(mvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()));
        assertMatches(body, schema);
        return body;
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
