package com.northgate.simple;

import com.northgate.simple.sync.entity.OutboxEvent;
import com.northgate.simple.sync.model.EventEnvelope;
import com.northgate.simple.sync.serializer.EventSerializer;
import com.northgate.simple.sync.serializer.JsonSerializer;
import com.northgate.simple.sync.task.ImportCurrentEventTask;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Events of the main backend, in its exact payload format, applied to the simple schema. */
class SyncImportTest extends PostgresTestBase {

    @Autowired
    ImportCurrentEventTask importEvent;

    @Autowired
    EventSerializer events;

    @Autowired
    JsonSerializer json;

    @Autowired
    JdbcTemplate jdbc;

    final LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(5);
    final UUID quoteId = UUID.randomUUID();
    final UUID policyId = UUID.randomUUID();
    final UUID agent = UUID.randomUUID();

    @Test
    void importsAQuoteAndItsPolicyOnceWithTheSameIds() {
        var created = envelope("QUOTE", quoteId, 1, 1, 1, "quote.quote.created", Map.ofEntries(
                Map.entry("businessName", "Panadería Sync"), Map.entry("businessType", "RETAIL_SHOP"),
                Map.entry("insuredValue", 100000), Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                Map.entry("startDate", start.toString()), Map.entry("expiredAt", "2027-01-10T00:00:00Z"),
                Map.entry("status", "OPEN"), Map.entry("reviewStatus", "NOT_REQUIRED"),
                Map.entry("marketId", "EXERCISE_EUR"), Map.entry("marketVersion", 1),
                Map.entry("createdBy", agent.toString()), Map.entry("businessIdType", "VAT"),
                Map.entry("businessIdNumber", "ES999")));
        assertThat(importEvent.execute(created)).isTrue();
        assertThat(importEvent.execute(created)).as("redelivery").isFalse();

        UUID cancellationId = UUID.randomUUID();
        importEvent.execute(envelope("POLICY", policyId, 1, 1, 2, "policy.policy.issued", Map.ofEntries(
                Map.entry("policyId", policyId.toString()), Map.entry("quoteId", quoteId.toString()),
                Map.entry("policyNumber", "POL-2026-900001"), Map.entry("businessName", "Panadería Sync"),
                Map.entry("businessType", "RETAIL_SHOP"), Map.entry("insuredValue", 100000),
                Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                Map.entry("startDate", start.toString()), Map.entry("endDate", start.plusYears(1).minusDays(1).toString()),
                Map.entry("versionNumber", 1), Map.entry("marketId", "EXERCISE_EUR"), Map.entry("marketVersion", 1),
                Map.entry("issuedAt", "2026-12-18T10:00:00Z"), Map.entry("issuedBy", agent.toString()),
                Map.entry("reason", "Client accepted"))));
        importEvent.execute(envelope("QUOTE", quoteId, 2, 1, 1, "quote.quote.issued",
                Map.of("policyId", policyId.toString(), "status", "ISSUED")));
        importEvent.execute(envelope("POLICY", policyId, 2, 1, 2, "policy.cancellation.scheduled", Map.of(
                "policyId", policyId.toString(), "cancellationId", cancellationId.toString(),
                "effectiveDate", start.plusMonths(2).toString(), "requestedAt", "2026-12-18T11:00:00Z",
                "requestedBy", agent.toString(), "reason", "Closing")));
        importEvent.execute(envelope("POLICY", policyId, 2, 2, 2, "policy.premium.movements.registered", Map.of(
                "policyId", policyId.toString(), "movementCount", 1, "movements", java.util.List.of(Map.ofEntries(
                        Map.entry("movementId", UUID.randomUUID().toString()), Map.entry("policyId", policyId.toString()),
                        Map.entry("type", "CANCELLATION"), Map.entry("amount", -175.07), Map.entry("currency", "EUR"),
                        Map.entry("effectiveDate", start.plusMonths(2).toString()),
                        Map.entry("createdAt", "2026-12-18T11:00:00Z"), Map.entry("performedBy", agent.toString()),
                        Map.entry("reason", "Closing"), Map.entry("cancellationId", cancellationId.toString()),
                        Map.entry("aggregateVersion", 2))))));

        var quote = jdbc.queryForMap("SELECT status, policy_id, version, origin, created_by FROM quotes WHERE id = ?",
                quoteId);
        assertThat(quote).containsEntry("status", "ISSUED").containsEntry("policy_id", policyId)
                .containsEntry("version", 2L).containsEntry("origin", "CURRENT").containsEntry("created_by", agent);
        var policy = jdbc.queryForMap("SELECT policy_number, version, origin FROM policies WHERE id = ?", policyId);
        assertThat(policy).containsEntry("policy_number", "POL-2026-900001").containsEntry("version", 2L)
                .containsEntry("origin", "CURRENT");
        assertThat(jdbc.queryForObject("SELECT amount FROM premium_movements WHERE policy_id = ?",
                java.math.BigDecimal.class, policyId)).isEqualByComparingTo("-175.07");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cancellations WHERE policy_id = ?", Long.class, policyId))
                .isEqualTo(1);

        // The main backend withdraws a pending endorsement (its payload sends versionNumber as text).
        UUID endorsementMovement = UUID.randomUUID();
        String endorseOn = start.plusMonths(1).toString();
        importEvent.execute(envelope("POLICY", policyId, 3, 1, 2, "policy.policy.endorsed", Map.of(
                "policyId", policyId.toString(), "versionNumber", "2", "previousVersionNumber", "1",
                "newInsuredValue", 150000, "newAnnualPremium", 315.00, "currency", "EUR",
                "effectiveDate", endorseOn, "performedBy", agent.toString(), "reason", "Expansion")));
        importEvent.execute(envelope("POLICY", policyId, 3, 2, 2, "policy.premium.movements.registered",
                movement(endorsementMovement, "ENDORSEMENT", 96.33, endorseOn, null, 3)));
        var withdrawn = envelope("POLICY", policyId, 4, 1, 2, "policy.endorsement.withdrawn", Map.of(
                "policyId", policyId.toString(), "versionNumber", "2", "effectiveDate", endorseOn,
                "withdrawnAt", "2026-12-18T12:00:00Z", "withdrawnBy", agent.toString(),
                "withdrawalReason", "Entered by mistake"));
        assertThat(importEvent.execute(withdrawn)).isTrue();
        assertThat(importEvent.execute(withdrawn)).as("redelivery").isFalse();
        importEvent.execute(envelope("POLICY", policyId, 4, 2, 2, "policy.premium.movements.registered",
                movement(UUID.randomUUID(), "ENDORSEMENT_REVERSAL", -96.33, endorseOn, endorsementMovement, 4)));

        assertThat(jdbc.queryForMap("SELECT withdrawal_reason, withdrawn_by FROM policy_versions "
                + "WHERE policy_id = ? AND version_number = 2", policyId))
                .containsEntry("withdrawal_reason", "Entered by mistake").containsEntry("withdrawn_by", agent);
        assertThat(jdbc.queryForObject("SELECT version FROM policies WHERE id = ?", Long.class, policyId))
                .isEqualTo(4L);
        assertThat(jdbc.queryForObject("SELECT sum(amount) FROM premium_movements WHERE policy_id = ? "
                + "AND type LIKE 'ENDORSEMENT%'", java.math.BigDecimal.class, policyId)).isEqualByComparingTo("0");
    }

    @Test
    void skipsEchoesOfItsOwnEvents() {
        var own = envelope("QUOTE", UUID.randomUUID(), 1, 1, 1, "quote.quote.issued",
                Map.of("policyId", UUID.randomUUID().toString(), "status", "ISSUED"));
        jdbc.update("INSERT INTO outbox (event_id, routing_key, body, created_at) VALUES (?, ?, ?, now())",
                own.eventId(), "simple.quote.quote.issued", events.marshal(own));
        assertThat(importEvent.execute(own)).isFalse();
    }

    @Autowired
    com.northgate.simple.sync.task.EventRecorder recorder;

    @Autowired
    com.northgate.simple.sync.repository.OutboxRepository outbox;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void publishesTheEventsOfAChangeInTheOrderTheyWereWritten() {
        jdbc.update("UPDATE outbox SET published_at = now() WHERE published_at IS NULL");
        UUID policy = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            var movement = new com.northgate.simple.ledger.common.entity.Movement(UUID.randomUUID(), policy, "ISSUANCE",
                    java.math.BigDecimal.TEN, "EUR", start, 1, null, null, "test", Instant.now(), agent);
            recorder.policy("PolicyIssued", "policy.policy.issued", policy, i + 1, Map.of("n", i), movement);
        }
        var keys = outbox.lockPending(50).stream().map(OutboxEvent::routingKey).toList();
        assertThat(keys).hasSize(10);
        for (int i = 0; i < 10; i += 2) {
            assertThat(keys.get(i)).endsWith("policy.policy.issued");
            assertThat(keys.get(i + 1)).endsWith("policy.premium.movements.registered");
        }
    }

    @Test
    void messagesRoundTripThroughTheMarshaller() {
        var envelope = envelope("QUOTE", quoteId, 3, 1, 1, "quote.quote.approved",
                Map.of("reviewStatus", "APPROVED", "reviewedBy", agent.toString(), "reviewReason", "ok"));
        var message = events.marshalMessage(new OutboxEvent(envelope.eventId(), "simple.quote.quote.approved",
                events.marshal(envelope), envelope.occurredAt()));
        assertThat(message.getMessageProperties().getAppId()).isEqualTo(EventSerializer.APP_ID);
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(envelope.eventId().toString());
        var back = events.unmarshalMessage(message);
        assertThat(back.eventId()).isEqualTo(envelope.eventId());
        assertThat(back.aggregateVersion()).isEqualTo(3);
        assertThat(back.payload().get("reviewReason").asString()).isEqualTo("ok");
    }

    private Map<String, Object> movement(UUID id, String type, double amount, String effectiveDate, UUID related,
            long version) {
        var m = new java.util.HashMap<String, Object>();
        m.put("movementId", id.toString());
        m.put("policyId", policyId.toString());
        m.put("type", type);
        m.put("amount", amount);
        m.put("currency", "EUR");
        m.put("effectiveDate", effectiveDate);
        m.put("createdAt", "2026-12-18T12:00:00Z");
        m.put("performedBy", agent.toString());
        m.put("reason", "r");
        m.put("policyVersionNumber", 2);
        m.put("relatedMovementId", related == null ? null : related.toString());
        m.put("aggregateVersion", version);
        return Map.of("policyId", policyId.toString(), "movementCount", 1, "movements", java.util.List.of(m));
    }

    private EventEnvelope envelope(String type, UUID aggregateId, long version, int sequence, int count,
            String routingKey, Map<String, Object> payload) {
        UUID correlation = UUID.randomUUID();
        return new EventEnvelope(UUID.randomUUID(), "Test", 2, type, aggregateId, version, sequence, count,
                Instant.parse("2026-12-18T09:00:00Z"), correlation, correlation, routingKey, json.marshalTree(payload));
    }
}
