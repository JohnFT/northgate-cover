package com.northgate.insurance.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/** Scenario B: concurrent retries of one command execute it exactly once. */
class IdempotentCommandConcurrencyTest extends ApplicationIntegrationTest {

    private static final int CONCURRENT_REQUESTS = 8;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock clock;

    @Test
    void concurrentRetriesWithOneKeyCreateOneQuoteAndReplayTheSameResponse() throws Exception {

        var api = new ApiClient(mvc, json);
        String token = api.login(TestUsers.create(context, Role.AGENT)).accessToken();
        UUID key = UUID.randomUUID();
        Map<String, Object> body = quote("Concurrent Cafe");

        var barrier = new CyclicBarrier(CONCURRENT_REQUESTS);
        var executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                Callable<MockHttpServletResponse> call = () -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return api.command(token, "/api/quotes", body, key);
                };
                futures.add(executor.submit(call));
            }

            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (var future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }

            assertThat(responses).allSatisfy(response -> assertThat(response.getStatus()).isEqualTo(201));

            var quoteIds = responses.stream().map(response -> {
                try {
                    return api.read(response).get("quoteId").asString();
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }).distinct().toList();
            assertThat(quoteIds).hasSize(1);

            long replays = responses.stream()
                    .filter(response -> "true".equals(response.getHeader("Idempotency-Replayed")))
                    .count();
            assertThat(replays).isEqualTo(CONCURRENT_REQUESTS - 1);

            UUID quoteId = UUID.fromString(quoteIds.getFirst());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM write_model.outbox_messages WHERE aggregate_id = ?",
                    Integer.class, quoteId)).isEqualTo(1);

        } finally {
            executor.shutdownNow();
        }

        // Same key, different request: rejected, never executed
        var conflict = api.command(token, "/api/quotes", quote("Another Cafe"), key);
        assertThat(conflict.getStatus()).isEqualTo(409);
        assertThat(api.read(conflict).get("code").asString()).isEqualTo("IDEMPOTENCY_CONFLICT");

        // Missing and malformed keys
        assertThat(api.read(api.command(token, "/api/quotes", body, null)).get("code").asString())
                .isEqualTo("INVALID_REQUEST");
    }

    private Map<String, Object> quote(String name) {
        return Map.of(
                "businessIdType", "VAT", "businessIdNumber", "ES1234",
                "businessName", name,
                "businessType", "OFFICE",
                "insuredValue", new BigDecimal("80000"),
                "startDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(1).toString(),
                "reason", "Idempotency test");
    }
}
