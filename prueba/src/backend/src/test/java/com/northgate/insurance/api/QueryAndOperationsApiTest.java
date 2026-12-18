package com.northgate.insurance.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Query REST API (6.23) and operations endpoints in the default
 * configuration (no RabbitMQ consumers): the read model is populated through
 * the audited rebuild endpoint, which replays the outbox history.
 */
class QueryAndOperationsApiTest extends ApplicationIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private Clock clock;

    private ApiClient api;

    private String agent;

    private String analyst;

    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiClient(mvc, json);
        agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();
        analyst = api.login(TestUsers.create(context, Role.RISK_ANALYST)).accessToken();
        admin = api.login(TestUsers.administrator(context)).accessToken();
    }

    @Test
    void createsAndProjectsQuotesByCurrency() throws Exception {
        var markets = api.read(api.get(agent, "/api/quotes/markets"));
        assertThat(markets.get("defaultCurrency").asString()).isEqualTo("EUR");
        assertThat(markets.get("markets").size()).isEqualTo(3);
        var body = new java.util.HashMap<String, Object>();
        body.put("businessName", "Export Office");
        body.put("businessType", "OFFICE");
        body.put("businessIdType", "EIN");
        body.put("businessIdNumber", "123456789");
        body.put("startDate", LocalDate.now(clock).toString());
        body.put("reason", "Market test");
        body.put("insuredValue", 10000);
        body.put("currency", "GBP");
        assertProblem(api.command(agent, "/api/quotes", body, UUID.randomUUID()), 400, "UNSUPPORTED_CURRENCY");
        body.put("currency", "EUR");
        body.put("businessIdNumber", "1".repeat(21));
        assertProblem(api.command(agent, "/api/quotes", body, UUID.randomUUID()), 400, "INVALID_BUSINESS_ID");
        body.put("businessIdNumber", "123456789");
        for (String currency : java.util.List.of("USD", "COP")) {
            body.put("currency", currency);
            body.put("insuredValue", 10000);
            assertProblem(api.command(agent, "/api/quotes", body, UUID.randomUUID()), 400, "INVALID_INSURED_VALUE");
            body.put("insuredValue", currency.equals("USD") ? 11000 : 7500000000L);
            var created = api.command(agent, "/api/quotes", body, UUID.randomUUID());
            assertThat(created.getStatus()).isEqualTo(201);
            api.command(admin, "/api/operations/projections/rebuild", Map.of("reason", "Market test"), null);
            var quote = api.read(api.get(agent, "/api/quotes/" + api.read(created).get("quoteId").asString()));
            assertThat(quote.get("marketId").asString()).isEqualTo("EXERCISE_" + currency);
            assertThat(quote.at("/annualPremium/currency").asString()).isEqualTo(currency);
            assertThat(quote.at("/annualPremium/amount").asInt()).isEqualTo(currency.equals("USD") ? 160 : 9900000);
            var matches = api.read(api.get(agent, "/api/quotes?businessIdNumber=123456789"));
            assertThat(ids(matches)).contains(quote.get("quoteId").asString());
            assertThat(quote.get("businessIdType").asString()).isEqualTo("EIN");
            assertThat(quote.get("businessIdNumber").asString()).isEqualTo("123456789");
        }
    }

    @Test
    void simulateQuotes() throws Exception {
        String path = "/api/quotes/simulations";
        var body = Map.of("businessType", "RESTAURANT", "insuredValues", java.util.List.of(500000, 600000));
        var response = api.command(agent, path, body, null);
        assertThat(response.getStatus()).isEqualTo(200);
        var result = api.read(response);
        assertThat(result.get("currency").asString()).isEqualTo("EUR");
        assertThat(result.at("/options/0/manualReviewRequired").asBoolean()).isFalse();
        assertThat(result.at("/options/1/manualReviewRequired").asBoolean()).isTrue();
        assertThat(result.at("/options/1/annualPremium").asInt()).isEqualTo(2244);
        for (var values : java.util.List.of(java.util.List.of(), java.util.Collections.nCopies(21, 500000),
                java.util.List.of(500000, 1))) {
            var invalid = api.command(agent, path, Map.of("businessType", "RESTAURANT", "insuredValues", values), null);
            assertThat(invalid.getStatus()).isEqualTo(400);
            if (values.size() == 2) assertThat(api.read(invalid).get("code").asString()).isEqualTo("INVALID_INSURED_VALUE");
        }
    }

    @Test
    void historyIncludesIssuedQuotesAndOrdersByDecisionInsteadOfCreation() throws Exception {
        String prefix = "History " + UUID.randomUUID().toString().substring(0, 8);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        UUID approved = createQuote(prefix + " A", today, "OFFICE", "600000");
        UUID rejected = createQuote(prefix + " B", today, "OFFICE", "600000");
        createQuote(prefix + " C", today, "OFFICE", "600000");

        var reason = Map.of("reason", "Risk assessment");
        assertThat(api.command(analyst, "/api/quotes/" + rejected + "/reject", reason, UUID.randomUUID())
                .getStatus()).isEqualTo(200);
        assertThat(api.command(analyst, "/api/quotes/" + approved + "/approve", reason, UUID.randomUUID())
                .getStatus()).isEqualTo(200);
        assertThat(api.command(agent, "/api/quotes/" + approved + "/issue", reason, UUID.randomUUID())
                .getStatus()).isEqualTo(201);
        assertThat(api.command(admin, "/api/operations/projections/rebuild", reason, null).getStatus())
                .isEqualTo(200);

        String query = "/api/quotes?businessName=" + prefix + "&reviewStatus=";
        assertThat(ids(api.read(api.get(analyst, query + "REJECTED")))).containsExactly(rejected.toString());
        for (String filter : java.util.List.of("APPROVED,REJECTED", "APPROVED&reviewStatus=REJECTED")) {
            var page = api.read(api.get(analyst, query + filter));
            assertThat(ids(page)).containsExactly(approved.toString(), rejected.toString());
            var first = page.get("content").get(0);
            assertThat(first.get("status").asString()).isEqualTo("ISSUED");
            assertThat(first.get("reviewStatus").asString()).isEqualTo("APPROVED");
            assertThat(first.get("reviewedAt").asString()).isNotBlank();
        }
    }

    @Test
    void searchPaginatesWithExactTotalsAndStableOrderAfterARebuild() throws Exception {

        String prefix = "Query " + UUID.randomUUID().toString().substring(0, 8);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        UUID first = createQuote(prefix + " A", today);
        UUID second = createQuote(prefix + " B", today);
        UUID third = createQuote(prefix + " C", today);

        var issued = api.command(agent, "/api/quotes/" + second + "/issue", Map.of("reason", "Accepted"),
                UUID.randomUUID());
        assertThat(issued.getStatus()).isEqualTo(201);
        UUID policyId = UUID.fromString(api.read(issued).get("policyId").asString());

        // Without consumers, nothing is projected yet
        assertThat(api.get(agent, "/api/quotes/" + first).getStatus()).isEqualTo(404);

        // Only administrators can rebuild; a reason is mandatory
        assertThat(api.command(agent, "/api/operations/projections/rebuild", Map.of("reason", "x"), null)
                .getStatus()).isEqualTo(403);
        assertThat(api.command(admin, "/api/operations/projections/rebuild", Map.of(), null).getStatus())
                .isEqualTo(400);

        var rebuild = api.command(admin, "/api/operations/projections/rebuild",
                Map.of("reason", "Integration test rebuild"), null);
        assertThat(rebuild.getStatus()).isEqualTo(200);
        JsonNode report = api.read(rebuild);
        assertThat(report.get("eventsReplayed").asLong()).isGreaterThanOrEqualTo(6);
        assertThat(report.get("stalledAggregates").asInt()).isZero();

        // Newest first, exact totals, stable pages
        var page0 = api.get(agent, "/api/quotes?businessName=" + prefix + "&size=2&page=0");
        assertThat(page0.getStatus()).isEqualTo(200);
        assertThat(page0.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        JsonNode body0 = api.read(page0);
        assertThat(body0.get("totalElements").asLong()).isEqualTo(3);
        assertThat(body0.get("totalPages").asLong()).isEqualTo(2);
        assertThat(ids(body0)).containsExactly(third.toString(), second.toString());

        JsonNode body1 = api.read(api.get(agent, "/api/quotes?businessName=" + prefix.toLowerCase()
                + "&size=2&page=1"));
        assertThat(ids(body1)).containsExactly(first.toString());

        JsonNode issuedOnly = api.read(api.get(analyst, "/api/quotes?businessName=" + prefix + "&status=ISSUED"));
        assertThat(ids(issuedOnly)).containsExactly(second.toString());

        // Policy lookup by policy number and by quote
        JsonNode policy = api.read(api.get(agent, "/api/policies/" + policyId));
        assertThat(policy.get("summary").get("projectedAggregateVersion").asLong()).isEqualTo(1);
        String policyNumber = policy.get("summary").get("policyNumber").asString();

        JsonNode byNumber = api.read(api.get(agent, "/api/policies?policyNumber=" + policyNumber));
        assertThat(byNumber.get("totalElements").asLong()).isEqualTo(1);
        JsonNode byQuote = api.read(api.get(agent, "/api/policies?quoteId=" + second));
        assertThat(byQuote.get("content").get(0).get("policyId").asString()).isEqualTo(policyId.toString());

        JsonNode movements = api.read(api.get(agent, "/api/policies/" + policyId + "/movements"));
        assertThat(movements.get("content").get(0).get("type").asString()).isEqualTo("ISSUE");

        // Rebuild is idempotent: running it again yields the same views
        assertThat(api.command(admin, "/api/operations/projections/rebuild", Map.of("reason", "Again"), null)
                .getStatus()).isEqualTo(200);
        assertThat(api.read(api.get(agent, "/api/quotes?businessName=" + prefix)).get("totalElements").asLong())
                .isEqualTo(3);
    }

    @Test
    void queryParametersAreValidatedAndMissingResourcesAreProblemDetails() throws Exception {

        assertProblem(api.get(agent, "/api/quotes?reviewStatus=PENDING,UNKNOWN"), 400, "VALIDATION_ERROR");
        assertProblem(api.get(agent, "/api/quotes?size=101"), 400, "VALIDATION_ERROR");
        assertProblem(api.get(agent, "/api/quotes?size=0"), 400, "VALIDATION_ERROR");
        assertProblem(api.get(agent, "/api/quotes?page=-1"), 400, "VALIDATION_ERROR");
        assertProblem(api.get(agent, "/api/quotes?status=UNKNOWN"), 400, "VALIDATION_ERROR");
        assertProblem(api.get(agent, "/api/policies?status=active-ish"), 400, "VALIDATION_ERROR");
        assertThat(api.get(agent, "/api/quotes?size=100").getStatus()).isEqualTo(200);

        assertProblem(api.get(agent, "/api/quotes/" + UUID.randomUUID()), 404, "QUOTE_NOT_FOUND");
        assertProblem(api.get(agent, "/api/policies/" + UUID.randomUUID()), 404, "POLICY_NOT_FOUND");
        assertProblem(api.get(agent, "/api/policies/" + UUID.randomUUID() + "/movements"), 404,
                "POLICY_NOT_FOUND");
    }

    @Test
    void endpointsRequireAuthenticationAndTheRightPermission() throws Exception {

        var anonymous = api.get(null, "/api/quotes");
        assertThat(anonymous.getStatus()).isEqualTo(401);
        assertThat(anonymous.getContentType()).contains("application/problem+json");

        assertThat(api.get("not-a-jwt", "/api/policies").getStatus()).isEqualTo(401);

        assertThat(api.get(agent, "/api/operations/outbox").getStatus()).isEqualTo(403);
        assertThat(api.get(analyst, "/api/operations/projections/stalled").getStatus()).isEqualTo(403);

        JsonNode status = api.read(api.get(admin, "/api/operations/outbox"));
        assertThat(status.get("publisherEnabled").asBoolean()).isFalse();
        assertThat(status.has("pending")).isTrue();

        assertThat(api.read(api.get(admin, "/api/operations/projections/stalled")).isArray()).isTrue();
    }

    @Test
    void apiDocumentationIsDisabledByDefault() throws Exception {
        assertThat(api.get(null, "/v3/api-docs").getStatus()).isEqualTo(404);
        assertThat(api.get(null, "/swagger-ui/index.html").getStatus()).isEqualTo(404);
        assertThat(api.get(null, "/actuator/health/readiness").getStatus()).isEqualTo(200);
        assertThat(api.get(null, "/actuator/env").getStatus()).isIn(401, 403, 404);
    }

    private UUID createQuote(String name, LocalDate start) throws Exception {
        return createQuote(name, start, "WORKSHOP", "40000");
    }

    private UUID createQuote(String name, LocalDate start, String type, String value) throws Exception {
        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", name,
                "businessType", type,
                "insuredValue", new BigDecimal(value),
                "startDate", start.toString(),
                "reason", "Query test"), UUID.randomUUID());
        assertThat(created.getStatus()).isEqualTo(201);
        return UUID.fromString(api.read(created).get("quoteId").asString());
    }

    private static java.util.List<String> ids(JsonNode page) {
        return page.get("content").valueStream().map(node -> node.get("quoteId").asString()).toList();
    }

    private void assertProblem(org.springframework.mock.web.MockHttpServletResponse response, int status,
            String code) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        JsonNode problem = api.read(response);
        assertThat(problem.get("code").asString()).isEqualTo(code);
        assertThat(problem.has("correlationId")).isTrue();
    }
}
