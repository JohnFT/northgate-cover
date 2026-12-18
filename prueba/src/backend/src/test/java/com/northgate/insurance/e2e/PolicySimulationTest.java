package com.northgate.insurance.e2e;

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
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

import com.northgate.insurance.ledger.api.interfaces.LedgerServiceInterface;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;

class PolicySimulationTest extends ApplicationIntegrationTest {
    @Autowired LedgerServiceInterface ledger;
    @Autowired PolicyRepositoryInterface policies;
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


    @BeforeEach
    void logIn() throws Exception {
        api = new ApiClient(mvc, json);
        agent = api.login(TestUsers.create(context, Role.AGENT)).accessToken();
    }

    @Test
    void simulationsMatchCommands() throws Exception {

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
        var issued = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Customer accepted"), UUID.randomUUID());
        assertThat(issued.getStatus()).isEqualTo(201);
        UUID policyId = UUID.fromString(api.read(issued).get("policyId").asString());

        var path = "/api/policies/" + policyId;
        // An endorsement effective today is in force at once, so another one can follow it.
        compare(policyId, path + "/endorsements", Map.of("insuredValue", 120000,
                "effectiveDate", start), "financialImpact", 201);
        compare(policyId, path + "/endorsements", Map.of("insuredValue", 150000,
                "effectiveDate", start.plusDays(10)), "financialImpact", 201);
        // One pending endorsement at a time: the simulation and the command are both rejected.
        for (var suffix : new String[] {"/endorsements/simulation", "/endorsements"}) {
            var rejected = api.command(agent, path + suffix, Map.of("insuredValue", 130000,
                    "effectiveDate", start.plusDays(5), "reason", "Second change"),
                    suffix.endsWith("simulation") ? null : UUID.randomUUID());
            assertThat(rejected.getStatus()).isEqualTo(409);
            assertThat(api.read(rejected).get("code").asString()).isEqualTo("ENDORSEMENT_ALREADY_SCHEDULED");
        }
        compare(policyId, path + "/cancel", Map.of("effectiveDate", start.plusDays(20)), "refund", 200);
    }

    @Test
    void bothPremiumsReachTheMarketMinimum() throws Exception {
        LocalDate start = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        var created = api.command(agent, "/api/quotes", Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", "Trattoria Lifecycle",
                "businessType", "RETAIL_SHOP",
                "insuredValue", new BigDecimal("45000"),
                "startDate", start.toString(),
                "reason", "New business"), UUID.randomUUID());

        assertThat(created.getStatus()).isEqualTo(201);
        UUID quoteId = UUID.fromString(api.read(created).get("quoteId").asString());
        var issued = api.command(agent, "/api/quotes/" + quoteId + "/issue",
                Map.of("reason", "Customer accepted"), UUID.randomUUID());
        assertThat(issued.getStatus()).isEqualTo(201);
        UUID policyId = UUID.fromString(api.read(issued).get("policyId").asString());

        var path = "/api/policies/" + policyId;
        var response = api.command(agent, path + "/endorsements/simulation",
                Map.of("insuredValue", 60000, "effectiveDate", start.plusDays(10)), null);
        assertThat(response.getStatus()).isEqualTo(200);
        var result = api.read(response);
        assertThat(result.get("businessType").asString()).isEqualTo("RETAIL_SHOP");
        assertThat(result.get("ratePerMille").decimalValue()).isEqualByComparingTo("2.10");
        assertThat(result.get("minimumPremium").decimalValue()).isEqualByComparingTo("150");
        assertThat(result.get("riskLoadingThreshold").decimalValue()).isEqualByComparingTo("500000");
        assertThat(result.get("riskLoadingFactor").decimalValue()).isEqualByComparingTo("1.10");
        assertThat(result.get("annualPremiumDifference").decimalValue()).isEqualByComparingTo("0");
        assertThat(result.get("financialImpact").decimalValue()).isEqualByComparingTo("0");
        var currentBreakdown = result.get("currentBreakdown");
        assertThat(currentBreakdown.get("insuredValue").decimalValue()).isEqualByComparingTo("45000");
        assertThat(currentBreakdown.get("basePremium").decimalValue()).isEqualByComparingTo("94.50");
        assertThat(currentBreakdown.get("riskLoading").decimalValue()).isEqualByComparingTo("0");
        assertThat(currentBreakdown.get("minimumPremiumAdjustment").decimalValue()).isEqualByComparingTo("55.50");
        assertThat(currentBreakdown.get("annualPremium").decimalValue()).isEqualByComparingTo("150");
        assertThat(currentBreakdown.get("riskLoadingApplied").asBoolean()).isFalse();
        var newBreakdown = result.get("newBreakdown");
        assertThat(newBreakdown.get("insuredValue").decimalValue()).isEqualByComparingTo("60000");
        assertThat(newBreakdown.get("basePremium").decimalValue()).isEqualByComparingTo("126.00");
        assertThat(newBreakdown.get("riskLoading").decimalValue()).isEqualByComparingTo("0");
        assertThat(newBreakdown.get("minimumPremiumAdjustment").decimalValue()).isEqualByComparingTo("24.00");
        assertThat(newBreakdown.get("annualPremium").decimalValue()).isEqualByComparingTo("150");
        assertThat(newBreakdown.get("riskLoadingApplied").asBoolean()).isFalse();
    }

    private void compare(UUID id, String path, Map<String, Object> body, String field, int status) throws Exception {
        var version = policies.findById(new PolicyId(id)).orElseThrow().getVersion();
        var movements = ledger.findByPolicyId(id);
        var preview = api.command(agent, path + "/simulation", body, null);
        assertThat(preview.getStatus()).isEqualTo(200);
        assertThat(policies.findById(new PolicyId(id)).orElseThrow().getVersion()).isEqualTo(version);
        assertThat(ledger.findByPolicyId(id)).containsExactlyInAnyOrderElementsOf(movements);
        var command = new java.util.HashMap<>(body);
        command.put("reason", "Customer request");
        var result = api.command(agent, path, command, UUID.randomUUID());
        assertThat(result.getStatus()).isEqualTo(status);
        assertThat(api.read(preview).get(field).decimalValue())
                .isEqualByComparingTo(api.read(result).get(field).decimalValue());
    }
}
