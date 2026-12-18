package com.northgate.simple;

import com.northgate.simple.sync.serializer.JsonSerializer;
import com.northgate.simple.sync.task.BackfillFromCurrentTask;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** The initial copy replays the main backend's outbox through the normal import. */
class BackfillFromCurrentTest extends PostgresTestBase {

    @Autowired
    BackfillFromCurrentTask backfill;

    @Autowired
    JsonSerializer json;

    @Autowired
    JdbcTemplate jdbc;

    final LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(5);
    final UUID quoteId = UUID.randomUUID();
    final UUID policyId = UUID.randomUUID();
    final UUID agent = UUID.randomUUID();
    final Instant t0 = Instant.parse("2026-12-01T09:00:00Z");

    @Test
    void copiesExistingQuotesAndPoliciesOnceAndSkipsItsOwnEvents() {
        // Inserted out of order on purpose: the copy orders by when they happened.
        UUID movementId = UUID.randomUUID();
        outbox(policyId, "POLICY", 1, 2, 2, t0.plusSeconds(60), "policy.premium.movements.registered", Map.of(
                "policyId", policyId.toString(), "movementCount", 1, "movements", List.of(Map.ofEntries(
                        Map.entry("movementId", movementId.toString()), Map.entry("policyId", policyId.toString()),
                        Map.entry("type", "ISSUANCE"), Map.entry("amount", 210.00), Map.entry("currency", "EUR"),
                        Map.entry("effectiveDate", start.toString()), Map.entry("policyVersionNumber", 1),
                        Map.entry("createdAt", "2026-12-01T09:01:00Z"), Map.entry("performedBy", agent.toString()),
                        Map.entry("reason", "Client accepted"), Map.entry("aggregateVersion", 1)))));
        outbox(quoteId, "QUOTE", 2, 1, 1, t0.plusSeconds(60), "quote.quote.issued",
                Map.of("policyId", policyId.toString(), "status", "ISSUED"));
        outbox(quoteId, "QUOTE", 1, 1, 1, t0, "quote.quote.created", Map.ofEntries(
                Map.entry("businessName", "Ferretería Backfill"), Map.entry("businessType", "RETAIL_SHOP"),
                Map.entry("insuredValue", 100000), Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                Map.entry("startDate", start.toString()), Map.entry("expiredAt", "2027-01-10T00:00:00Z"),
                Map.entry("status", "OPEN"), Map.entry("reviewStatus", "NOT_REQUIRED"),
                Map.entry("marketId", "EXERCISE_EUR"), Map.entry("marketVersion", 1),
                Map.entry("createdBy", agent.toString()), Map.entry("businessIdType", "VAT"),
                Map.entry("businessIdNumber", "ES888")));
        outbox(policyId, "POLICY", 1, 1, 2, t0.plusSeconds(60), "policy.policy.issued", Map.ofEntries(
                Map.entry("policyId", policyId.toString()), Map.entry("quoteId", quoteId.toString()),
                Map.entry("policyNumber", "POL-2026-900777"), Map.entry("businessName", "Ferretería Backfill"),
                Map.entry("businessType", "RETAIL_SHOP"), Map.entry("insuredValue", 100000),
                Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                Map.entry("startDate", start.toString()),
                Map.entry("endDate", start.plusYears(1).minusDays(1).toString()), Map.entry("versionNumber", 1),
                Map.entry("marketId", "EXERCISE_EUR"), Map.entry("marketVersion", 1),
                Map.entry("issuedAt", "2026-12-01T09:01:00Z"), Map.entry("issuedBy", agent.toString()),
                Map.entry("reason", "Client accepted")));
        // An echo of an event this backend produced itself: already in its own outbox.
        UUID echoQuote = UUID.randomUUID();
        UUID echo = outbox(echoQuote, "QUOTE", 1, 1, 1, t0, "quote.quote.issued",
                Map.of("policyId", UUID.randomUUID().toString(), "status", "ISSUED"));
        jdbc.update("INSERT INTO simple.outbox (event_id, routing_key, body, created_at) VALUES (?, ?, '{}', now())",
                echo, "simple.quote.quote.issued");

        backfill.execute();

        var quote = jdbc.queryForMap("SELECT status, policy_id, version, origin FROM simple.quotes WHERE id = ?",
                quoteId);
        assertThat(quote).containsEntry("status", "ISSUED").containsEntry("policy_id", policyId)
                .containsEntry("version", 2L).containsEntry("origin", "CURRENT");
        var policy = jdbc.queryForMap("SELECT policy_number, version, origin FROM simple.policies WHERE id = ?",
                policyId);
        assertThat(policy).containsEntry("policy_number", "POL-2026-900777").containsEntry("version", 1L)
                .containsEntry("origin", "CURRENT");
        assertThat(count("SELECT count(*) FROM simple.premium_movements WHERE id = ?", movementId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM simple.quotes WHERE id = ?", echoQuote)).isZero();

        assertThat(backfill.execute()).as("second run").isZero();
        assertThat(count("SELECT count(*) FROM simple.premium_movements WHERE policy_id = ?", policyId)).isEqualTo(1);
    }

    private long count(String sql, UUID id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }

    private UUID outbox(UUID aggregateId, String type, long version, int sequence, int count, Instant at,
            String routingKey, Map<String, Object> payload) {
        UUID eventId = UUID.randomUUID();
        UUID correlation = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO write_model.outbox_messages (event_id, event_type, schema_version, aggregate_type,
                    aggregate_id, aggregate_version, event_sequence, version_event_count, occurred_at,
                    correlation_id, causation_id, routing_key, payload)
                VALUES (?, 'Test', 2, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                """, eventId, type, aggregateId, version, sequence, count, Timestamp.from(at), correlation,
                correlation, routingKey, json.marshal(payload));
        return eventId;
    }
}
