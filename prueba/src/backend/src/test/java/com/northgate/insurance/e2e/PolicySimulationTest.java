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
        compare(policyId, path + "/endorsements", Map.of("insuredValue", 150000,
                "effectiveDate", start.plusDays(10)), "financialImpact", 201);
        compare(policyId, path + "/endorsements", Map.of("insuredValue", 120000,
                "effectiveDate", start.plusDays(5)), "financialImpact", 201);
        compare(policyId, path + "/cancel", Map.of("effectiveDate", start.plusDays(20)), "refund", 200);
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
