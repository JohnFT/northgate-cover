package com.northgate.insurance.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.sync.internal.application.SimpleEventImporter;

import tools.jackson.databind.ObjectMapper;

/** Events exactly as the simple backend publishes them, imported into the write model and the outbox. */
class SimpleEventImporterIntegrationTest extends ApplicationIntegrationTest {

    @Autowired
    SimpleEventImporter importer;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    final UUID quoteId = UUID.randomUUID();
    final UUID policyId = UUID.randomUUID();
    final UUID cancellationId = UUID.randomUUID();
    final UUID simpleUser = UUID.randomUUID();
    final LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(3);
    final String policyNumber = "POL-2099-" + ThreadLocalRandom.current().nextInt(100000, 999999);

    @Test
    void importsTheLifecycleOfASimpleBackendPolicy() {
        var created = event("QuoteCreated", "QUOTE", quoteId, 1, 1, 1, "quote.quote.created", Map.ofEntries(
                Map.entry("businessName", "Ferretería Simple"), Map.entry("businessType", "RETAIL_SHOP"),
                Map.entry("insuredValue", 100000), Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                Map.entry("startDate", start.toString()),
                Map.entry("expiredAt", java.time.Instant.now().plusSeconds(86400).toString()),
                Map.entry("status", "OPEN"), Map.entry("reviewStatus", "NOT_REQUIRED"),
                Map.entry("marketId", "EXERCISE_EUR"), Map.entry("marketVersion", 1),
                Map.entry("createdBy", simpleUser.toString()), Map.entry("businessIdType", "VAT"),
                Map.entry("businessIdNumber", "ES777")));
        assertThat(importer.importEvent(created)).isTrue();
        assertThat(importer.importEvent(created)).as("redelivery").isFalse();

        importer.importEvent(event("PolicyIssued", "POLICY", policyId, 1, 1, 2, "policy.policy.issued",
                Map.ofEntries(Map.entry("policyId", policyId.toString()), Map.entry("quoteId", quoteId.toString()),
                        Map.entry("policyNumber", policyNumber), Map.entry("businessName", "Ferretería Simple"),
                        Map.entry("businessType", "RETAIL_SHOP"), Map.entry("insuredValue", 100000),
                        Map.entry("annualPremium", 210.00), Map.entry("currency", "EUR"),
                        Map.entry("startDate", start.toString()),
                        Map.entry("endDate", start.plusYears(1).minusDays(1).toString()),
                        Map.entry("versionNumber", 1), Map.entry("marketId", "EXERCISE_EUR"),
                        Map.entry("marketVersion", 1), Map.entry("issuedAt", java.time.Instant.now().toString()),
                        Map.entry("issuedBy", simpleUser.toString()), Map.entry("reason", "Client accepted"))));
        importer.importEvent(movements(1, 2, "ISSUE", 210.00, 1, null, null));
        importer.importEvent(event("QuoteIssued", "QUOTE", quoteId, 2, 1, 1, "quote.quote.issued",
                Map.of("policyId", policyId.toString(), "status", "ISSUED")));

        LocalDate cancelOn = start.plusMonths(2);
        importer.importEvent(event("CancellationScheduled", "POLICY", policyId, 2, 1, 2,
                "policy.cancellation.scheduled", Map.of("policyId", policyId.toString(),
                        "cancellationId", cancellationId.toString(), "effectiveDate", cancelOn.toString(),
                        "requestedAt", java.time.Instant.now().toString(), "requestedBy", simpleUser.toString(),
                        "reason", "Closing")));
        UUID refund = UUID.randomUUID();
        importer.importEvent(movements(2, 2, "CANCELLATION", -175.07, null, cancellationId, null, refund));
        importer.importEvent(event("CancellationWithdrawn", "POLICY", policyId, 3, 1, 2,
                "policy.cancellation.withdrawn", Map.of("policyId", policyId.toString(),
                        "cancellationId", cancellationId.toString(), "effectiveDate", cancelOn.toString(),
                        "withdrawnAt", java.time.Instant.now().toString(), "withdrawnBy", simpleUser.toString(),
                        "withdrawalReason", "Stays")));
        importer.importEvent(movements(3, 2, "CANCELLATION_REVERSAL", 175.07, null, cancellationId, refund,
                UUID.randomUUID()));

        assertThat(jdbc.queryForMap("SELECT status, policy_id, version FROM write_model.quotes WHERE id = ?",
                quoteId)).containsEntry("status", "ISSUED").containsEntry("policy_id", policyId)
                .containsEntry("version", 2L);
        assertThat(jdbc.queryForMap("SELECT policy_number, version, issued_by FROM write_model.policies WHERE id = ?",
                policyId)).containsEntry("policy_number", policyNumber).containsEntry("version", 3L)
                .containsEntry("issued_by", SimpleEventImporter.SYNC_USER);
        assertThat(jdbc.queryForObject("SELECT sum(amount) FROM write_model.premium_movements WHERE policy_id = ?",
                BigDecimal.class, policyId)).isEqualByComparingTo("210.00");
        assertThat(jdbc.queryForObject(
                "SELECT withdrawn_by FROM write_model.cancellation_requests WHERE id = ?", UUID.class,
                cancellationId)).isEqualTo(SimpleEventImporter.SYNC_USER);

        // Re-emitted through the outbox with the same ids and the actor mapped.
        assertThat(jdbc.queryForList("""
                SELECT routing_key FROM write_model.outbox_messages
                WHERE aggregate_id IN (?, ?) ORDER BY aggregate_type, aggregate_version, event_sequence
                """, String.class, policyId, quoteId)).containsExactly(
                "policy.policy.issued", "policy.premium.movements.registered",
                "policy.cancellation.scheduled", "policy.premium.movements.registered",
                "policy.cancellation.withdrawn", "policy.premium.movements.registered",
                "quote.quote.created", "quote.quote.issued");
        assertThat(jdbc.queryForObject("""
                SELECT payload->>'createdBy' FROM write_model.outbox_messages
                WHERE aggregate_id = ? AND routing_key = 'quote.quote.created'
                """, String.class, quoteId)).isEqualTo(SimpleEventImporter.SYNC_USER.toString());

        // An endorsement withdrawn in the simple backend: the version is marked and its premium change reversed.
        LocalDate endorseOn = start.plusMonths(1);
        importer.importEvent(event("PolicyEndorsed", "POLICY", policyId, 4, 1, 2, "policy.policy.endorsed",
                Map.of("policyId", policyId.toString(), "versionNumber", 2, "previousVersionNumber", 1,
                        "newInsuredValue", 150000, "newAnnualPremium", 315.00, "currency", "EUR",
                        "effectiveDate", endorseOn.toString(), "performedBy", simpleUser.toString(),
                        "reason", "Expansion")));
        UUID endorsementMovement = UUID.randomUUID();
        importer.importEvent(movements(4, 2, "ENDORSEMENT", 96.33, 2, null, null, endorsementMovement));
        var withdrawn = event("EndorsementWithdrawn", "POLICY", policyId, 5, 1, 2,
                "policy.endorsement.withdrawn", Map.of("policyId", policyId.toString(), "versionNumber", 2,
                        "effectiveDate", endorseOn.toString(), "withdrawnAt", java.time.Instant.now().toString(),
                        "withdrawnBy", simpleUser.toString(), "withdrawalReason", "Entered by mistake"));
        assertThat(importer.importEvent(withdrawn)).isTrue();
        assertThat(importer.importEvent(withdrawn)).as("redelivery").isFalse();
        importer.importEvent(movements(5, 2, "ENDORSEMENT_REVERSAL", -96.33, 2, null, endorsementMovement));

        assertThat(jdbc.queryForMap("""
                SELECT withdrawn_by, withdrawal_reason FROM write_model.policy_versions
                WHERE policy_id = ? AND version_number = 2
                """, policyId)).containsEntry("withdrawn_by", SimpleEventImporter.SYNC_USER)
                .containsEntry("withdrawal_reason", "Entered by mistake");
        assertThat(jdbc.queryForObject("SELECT version FROM write_model.policies WHERE id = ?", Long.class,
                policyId)).isEqualTo(5L);
        assertThat(jdbc.queryForObject("SELECT sum(amount) FROM write_model.premium_movements WHERE policy_id = ?",
                BigDecimal.class, policyId)).isEqualByComparingTo("210.00");
        assertThat(jdbc.queryForList("""
                SELECT routing_key FROM write_model.outbox_messages
                WHERE aggregate_id = ? AND aggregate_version = 5 ORDER BY event_sequence
                """, String.class, policyId)).containsExactly(
                "policy.endorsement.withdrawn", "policy.premium.movements.registered");
    }

    @Test
    void rejectsAVersionThatDoesNotFollowTheWriteModel() {
        var orphan = event("PolicyEndorsed", "POLICY", UUID.randomUUID(), 5, 1, 2, "policy.policy.endorsed",
                Map.of("policyId", UUID.randomUUID().toString(), "versionNumber", 2, "newInsuredValue", 1,
                        "newAnnualPremium", 1, "currency", "EUR", "effectiveDate", start.toString(),
                        "performedBy", simpleUser.toString(), "reason", "x"));
        assertThatThrownBy(() -> importer.importEvent(orphan)).isInstanceOf(RuntimeException.class);
    }

    private byte[] movements(long version, int sequence, String type, double amount, Integer versionNumber,
            UUID cancellation, UUID related) {
        return movements(version, sequence, type, amount, versionNumber, cancellation, related, UUID.randomUUID());
    }

    private byte[] movements(long version, int sequence, String type, double amount, Integer versionNumber,
            UUID cancellation, UUID related, UUID movementId) {
        var m = new LinkedHashMap<String, Object>();
        m.put("movementId", movementId.toString());
        m.put("policyId", policyId.toString());
        m.put("type", type);
        m.put("amount", amount);
        m.put("currency", "EUR");
        m.put("effectiveDate", (cancellation == null ? start : start.plusMonths(2)).toString());
        m.put("createdAt", java.time.Instant.now().toString());
        m.put("performedBy", simpleUser.toString());
        m.put("reason", "r");
        m.put("policyVersionNumber", versionNumber);
        m.put("cancellationId", cancellation == null ? null : cancellation.toString());
        m.put("relatedMovementId", related == null ? null : related.toString());
        m.put("aggregateVersion", version);
        return event("PolicyPremiumMovementsRegistered", "POLICY", policyId, version, sequence, 2,
                "policy.premium.movements.registered",
                Map.of("policyId", policyId.toString(), "movementCount", 1, "movements", List.of(m)));
    }

    private byte[] event(String type, String aggregateType, UUID aggregateId, long version, int sequence, int count,
            String routingKey, Map<String, Object> payload) {
        UUID correlation = UUID.randomUUID();
        var envelope = new LinkedHashMap<String, Object>();
        envelope.put("eventId", UUID.randomUUID().toString());
        envelope.put("eventType", type);
        envelope.put("schemaVersion", 2);
        envelope.put("aggregateType", aggregateType);
        envelope.put("aggregateId", aggregateId.toString());
        envelope.put("aggregateVersion", version);
        envelope.put("eventSequence", sequence);
        envelope.put("versionEventCount", count);
        envelope.put("occurredAt", java.time.Instant.now().toString());
        envelope.put("correlationId", correlation.toString());
        envelope.put("causationId", correlation.toString());
        envelope.put("routingKey", routingKey);
        envelope.put("payload", payload);
        return json.writeValueAsString(envelope).getBytes(StandardCharsets.UTF_8);
    }
}
