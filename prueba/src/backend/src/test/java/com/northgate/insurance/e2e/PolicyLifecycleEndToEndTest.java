package com.northgate.insurance.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.MessagingIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Scenario A: the complete business lifecycle through the real pipeline:
 * REST command → aggregate → outbox → RabbitMQ (publisher confirms) →
 * projection listener → read model → query API.
 */
class PolicyLifecycleEndToEndTest extends MessagingIntegrationTest {

    private static final Duration PROJECTION_TIMEOUT = Duration.ofSeconds(20);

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

    @BeforeEach
    void logIn() throws Exception {
        api = new ApiClient(mvc, json);
        agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();
        analyst = api.login(TestUsers.create(context, Role.RISK_ANALYST)).accessToken();
    }

    @Test
    void quoteToPolicyToEndorsementToCancellationAndWithdrawal() throws Exception {

        // Endorsement and cancellation require a policy in force today, so the
        // term starts today (quotes accept start dates from today to today + 60).
        LocalDate start = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        // 1. Quote: RESTAURANT, 100,000 EUR → 100 × 3.40 = 340.00
        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", "Trattoria Lifecycle",
                "businessType", "RESTAURANT",
                "insuredValue", new BigDecimal("100000"),
                "startDate", start.toString(),
                "reason", "New business"), UUID.randomUUID());

        assertThat(created.getStatus()).isEqualTo(201);
        UUID quoteId = UUID.fromString(api.read(created).get("quoteId").asString());
        long quoteVersion = api.read(created).get("aggregateVersion").asLong();
        assertThat(created.getHeader("Location")).isEqualTo("/api/quotes/" + quoteId);

        JsonNode quote = awaitProjected(agent, "/api/quotes/" + quoteId, quoteVersion);
        assertThat(quote.get("status").asString()).isEqualTo("OPEN");
        assertThat(quote.get("reviewStatus").asString()).isEqualTo("NOT_REQUIRED");
        assertThat(quote.get("annualPremium").get("amount").decimalValue()).isEqualByComparingTo("340.00");
        assertThat(quote.get("annualPremium").get("currency").asString()).isEqualTo("EUR");

        // 2. Issue
        var issued = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Customer accepted"), UUID.randomUUID());
        assertThat(issued.getStatus()).isEqualTo(201);
        UUID policyId = UUID.fromString(api.read(issued).get("policyId").asString());
        long policyVersion = api.read(issued).get("aggregateVersion").asLong();

        JsonNode policy = awaitProjected(agent, "/api/policies/" + policyId, policyVersion);
        assertThat(policy.get("summary").get("status").asString()).isEqualTo("ACTIVE");
        JsonNode future = api.read(api.get(agent, "/api/policies/" + policyId + "?asOf=" + start.minusDays(1)));
        assertThat(future.get("summary").get("status").asString()).isEqualTo("PENDING");
        assertThat(policy.get("summary").get("netPremium").get("amount").decimalValue())
                .isEqualByComparingTo("340.00");
        assertThat(policy.get("versions")).hasSize(1);

        awaitProjected(agent, "/api/quotes/" + quoteId, quoteVersion + 1);
        assertThat(api.read(api.get(agent, "/api/quotes/" + quoteId)).get("status").asString()).isEqualTo("ISSUED");

        // A quote is issued at most once: the handler finds the existing policy first
        var reissue = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Second attempt"), UUID.randomUUID());
        assertThat(reissue.getStatus()).isEqualTo(409);
        assertThat(api.read(reissue).get("code").asString()).isEqualTo("POLICY_ALREADY_EXISTS");

        // 3. Endorse from day 30 of the term
        var endorsed = api.command(agent, "/api/policies/" + policyId + "/endorsements", Map.of(
                "insuredValue", new BigDecimal("150000"),
                "effectiveDate", start.plusDays(30).toString(),
                "reason", "Extension"), UUID.randomUUID());
        assertThat(endorsed.getStatus()).isEqualTo(201);
        policyVersion = api.read(endorsed).get("aggregateVersion").asLong();
        BigDecimal endorsementImpact = api.read(endorsed).get("financialImpact").decimalValue();
        assertThat(endorsementImpact).isPositive();

        policy = awaitProjected(agent, "/api/policies/" + policyId, policyVersion);
        assertThat(policy.get("versions")).hasSize(2);

        // 4. Schedule a cancellation; ACTIVE filter still returns it while in force
        var cancelled = api.command(agent, "/api/policies/" + policyId + "/cancel", Map.of(
                "effectiveDate", start.plusDays(60).toString(),
                "reason", "Business closing"), UUID.randomUUID());
        assertThat(cancelled.getStatus()).isEqualTo(200);
        policyVersion = api.read(cancelled).get("aggregateVersion").asLong();
        BigDecimal refund = api.read(cancelled).get("financialImpact").decimalValue();
        assertThat(refund).isNegative();

        awaitProjected(agent, "/api/policies/" + policyId, policyVersion);

        LocalDate inForce = start.plusDays(40);
        JsonNode active = api.read(api.get(agent, "/api/policies?status=ACTIVE&asOf=" + inForce
                + "&policyNumber=" + policy.get("summary").get("policyNumber").asString()));
        assertThat(active.get("totalElements").asLong()).isEqualTo(1);
        assertThat(active.get("content").get(0).get("status").asString()).isEqualTo("CANCELLATION_SCHEDULED");

        JsonNode afterCancellation = api.read(api.get(agent, "/api/policies/" + policyId
                + "?asOf=" + start.plusDays(61)));
        assertThat(afterCancellation.get("summary").get("status").asString()).isEqualTo("CANCELLED");

        // 5. Withdraw: the refund is reversed by a compensating movement
        var withdrawn = api.command(agent, "/api/policies/" + policyId + "/cancellation/withdraw",
                Map.of("reason", "Customer stays"), UUID.randomUUID());
        assertThat(withdrawn.getStatus()).isEqualTo(200);
        policyVersion = api.read(withdrawn).get("aggregateVersion").asLong();

        policy = awaitProjected(agent, "/api/policies/" + policyId + "?asOf=" + inForce, policyVersion);
        assertThat(policy.get("summary").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(policy.get("latestCancellation").get("status").asString()).isEqualTo("WITHDRAWN");

        JsonNode movements = api.read(api.get(agent, "/api/policies/" + policyId + "/movements"));
        assertThat(movements.get("totalElements").asLong()).isEqualTo(4);
        assertThat(movements.get("content").valueStream().map(m -> m.get("type").asString()).toList())
                .containsExactly("ISSUE", "ENDORSEMENT", "CANCELLATION", "CANCELLATION_REVERSAL");

        BigDecimal net = policy.get("summary").get("netPremium").get("amount").decimalValue();
        assertThat(net).isEqualByComparingTo(new BigDecimal("340.00").add(endorsementImpact));
    }

    @Test
    void pendingEndorsementCanBeWithdrawnBeforeItTakesEffect() throws Exception {

        LocalDate start = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", "Trattoria Withdraw",
                "businessType", "RESTAURANT",
                "insuredValue", new BigDecimal("100000"),
                "startDate", start.toString(),
                "reason", "New business"), UUID.randomUUID());
        UUID quoteId = UUID.fromString(api.read(created).get("quoteId").asString());
        var issued = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Customer accepted"), UUID.randomUUID());
        UUID policyId = UUID.fromString(api.read(issued).get("policyId").asString());
        String path = "/api/policies/" + policyId;

        var endorsed = api.command(agent, path + "/endorsements", Map.of(
                "insuredValue", new BigDecimal("150000"),
                "effectiveDate", start.plusDays(30).toString(),
                "reason", "Extension"), UUID.randomUUID());
        assertThat(endorsed.getStatus()).isEqualTo(201);
        BigDecimal impact = api.read(endorsed).get("financialImpact").decimalValue();

        // Version 1 is not an endorsement and is not pending.
        var notPending = api.command(agent, path + "/endorsements/1/withdraw",
                Map.of("reason", "Mistake"), UUID.randomUUID());
        assertThat(notPending.getStatus()).isEqualTo(409);
        assertThat(api.read(notPending).get("code").asString()).isEqualTo("ENDORSEMENT_NOT_PENDING");

        UUID key = UUID.randomUUID();
        var withdrawn = api.command(agent, path + "/endorsements/2/withdraw",
                Map.of("reason", "Entered by mistake"), key);
        assertThat(withdrawn.getStatus()).isEqualTo(200);
        assertThat(api.read(withdrawn).get("financialImpact").decimalValue()).isEqualByComparingTo(impact.negate());
        long policyVersion = api.read(withdrawn).get("aggregateVersion").asLong();

        // Same key and body: same answer, nothing new recorded.
        var replay = api.command(agent, path + "/endorsements/2/withdraw",
                Map.of("reason", "Entered by mistake"), key);
        assertThat(replay.getStatus()).isEqualTo(200);
        assertThat(api.read(replay).get("aggregateVersion").asLong()).isEqualTo(policyVersion);

        JsonNode policy = awaitProjected(agent, path, policyVersion);
        JsonNode version2 = policy.get("versions").valueStream()
                .filter(v -> v.get("versionNumber").asLong() == 2).findFirst().orElseThrow();
        assertThat(version2.get("withdrawalReason").asString()).isEqualTo("Entered by mistake");
        assertThat(policy.get("summary").get("netPremium").get("amount").decimalValue()).isEqualByComparingTo("340.00");

        JsonNode movements = api.read(api.get(agent, path + "/movements"));
        assertThat(movements.get("content").valueStream().map(m -> m.get("type").asString()).toList())
                .containsExactly("ISSUE", "ENDORSEMENT", "ENDORSEMENT_REVERSAL");

        // On day 40 the insured value is still the original one.
        JsonNode later = api.read(api.get(agent, path + "?asOf=" + start.plusDays(40)));
        assertThat(later.get("summary").get("currentInsuredValue").get("amount").decimalValue()).isEqualByComparingTo("100000");

        // With nothing pending, a new endorsement is accepted again as version 3.
        var again = api.command(agent, path + "/endorsements", Map.of(
                "insuredValue", new BigDecimal("120000"),
                "effectiveDate", start.plusDays(30).toString(),
                "reason", "Right value"), UUID.randomUUID());
        assertThat(again.getStatus()).isEqualTo(201);
        assertThat(api.read(again).get("policyVersionNumber").asLong()).isEqualTo(3);
    }

    @Test
    void highValueQuoteRequiresApprovalBeforeIssuance() throws Exception {

        LocalDate start = LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(5);

        // OFFICE, 600,000 EUR > 500,000 threshold → review and risk loading: 600 × 1.20 × 1.10 = 792.00
        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", "Large Office",
                "businessType", "OFFICE",
                "insuredValue", new BigDecimal("600000"),
                "startDate", start.toString(),
                "reason", "New business"), UUID.randomUUID());
        assertThat(created.getStatus()).isEqualTo(201);
        UUID quoteId = UUID.fromString(api.read(created).get("quoteId").asString());

        JsonNode quote = awaitProjected(agent, "/api/quotes/" + quoteId, 1);
        assertThat(quote.get("reviewStatus").asString()).isEqualTo("PENDING");
        assertThat(quote.get("manualReviewRequired").asBoolean()).isTrue();
        assertThat(quote.get("annualPremium").get("amount").decimalValue()).isEqualByComparingTo("792.00");

        var early = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Too early"), UUID.randomUUID());
        assertThat(early.getStatus()).isEqualTo(409);
        assertThat(api.read(early).get("code").asString()).isEqualTo("QUOTE_REVIEW_REQUIRED");

        // Agents cannot approve
        var forbidden = api.command(agent, "/api/quotes/" + quoteId + "/approve",
                Map.of("reason", "Self approval"), UUID.randomUUID());
        assertThat(forbidden.getStatus()).isEqualTo(403);

        var approved = api.command(analyst, "/api/quotes/" + quoteId + "/approve",
                Map.of("reason", "Risk acceptable"), UUID.randomUUID());
        assertThat(approved.getStatus()).isEqualTo(200);

        var issued = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Approved"), UUID.randomUUID());
        assertThat(issued.getStatus()).isEqualTo(201);

        quote = awaitProjected(agent, "/api/quotes/" + quoteId, 3);
        assertThat(quote.get("reviewStatus").asString()).isEqualTo("APPROVED");
        assertThat(quote.get("status").asString()).isEqualTo("ISSUED");
        assertThat(quote.get("annualPremium").get("amount").decimalValue()).isEqualByComparingTo("792.00");
    }

    private JsonNode awaitProjected(String token, String path, long version) throws Exception {
        return com.northgate.insurance.support.Eventually.await(path + " at version " + version,
                PROJECTION_TIMEOUT, () -> {
                    var response = api.get(token, path);
                    if (response.getStatus() != 200) {
                        return null;
                    }
                    JsonNode body = api.read(response);
                    JsonNode versionNode = body.has("summary")
                            ? body.get("summary").get("projectedAggregateVersion")
                            : body.get("projectedAggregateVersion");
                    return versionNode.asLong() >= version ? body : null;
                });
    }
}
