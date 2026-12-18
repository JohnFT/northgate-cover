package com.northgate.insurance.sync.internal.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Applies one simple-backend event to the write model and queues it in the
 * outbox, in one transaction. The outbox primary key (event id) makes it
 * idempotent; the write model triggers reject out-of-order or conflicting
 * versions, and the message then goes to the dead letter queue.
 */
public class SimpleEventImporter {

    /** Performer of imported changes: the simple backend's users do not exist here (V30). */
    public static final UUID SYNC_USER = UUID.fromString("00000000-0000-0000-0000-00000000517e");

    private static final Logger LOG = LoggerFactory.getLogger(SimpleEventImporter.class);

    private static final List<String> ACTOR_FIELDS = List.of("createdBy", "reviewedBy", "issuedBy", "performedBy",
            "requestedBy", "withdrawnBy");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public SimpleEventImporter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** @param body the RabbitMQ message body (envelope with nested payload) */
    @Transactional
    public boolean importEvent(byte[] body) {
        JsonNode e = json.readTree(body);
        UUID eventId = UUID.fromString(e.get("eventId").asString());
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM write_model.outbox_messages WHERE event_id = ?)", Boolean.class,
                eventId))) {
            return false;
        }
        String routingKey = e.get("routingKey").asString();
        UUID id = UUID.fromString(e.get("aggregateId").asString());
        long version = e.get("aggregateVersion").asLong();
        Timestamp occurredAt = ts(e.get("occurredAt").asString());
        ObjectNode p = (ObjectNode) e.get("payload").deepCopy();
        mapActors(p);

        switch (routingKey) {
            case "quote.quote.created" -> jdbc.update("""
                    INSERT INTO write_model.quotes (id, business_name, business_type, insured_value, annual_premium,
                        currency, start_date, created_at, expired_at, status, review_status, market_id,
                        market_version, policy_id, version, persistence_version, business_id_type, business_id_number)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, NULL, ?, 0, ?, ?)
                    """, id, text(p, "businessName"), text(p, "businessType"), p.get("insuredValue").decimalValue(),
                    p.get("annualPremium").decimalValue(), text(p, "currency"), date(p, "startDate"), occurredAt,
                    ts(text(p, "expiredAt")), text(p, "reviewStatus"), text(p, "marketId"),
                    p.get("marketVersion").asInt(), version, text(p, "businessIdType"), text(p, "businessIdNumber"));
            case "quote.quote.approved", "quote.quote.rejected" -> jdbc.update("""
                    UPDATE write_model.quotes SET review_status = ?, version = ?,
                        persistence_version = persistence_version + 1
                    WHERE id = ?
                    """, text(p, "reviewStatus"), version, id);
            case "quote.quote.issued" -> jdbc.update("""
                    UPDATE write_model.quotes SET status = 'ISSUED', policy_id = ?, version = ?,
                        persistence_version = persistence_version + 1
                    WHERE id = ?
                    """, uuid(p, "policyId"), version, id);
            case "policy.policy.issued" -> {
                jdbc.update("""
                        INSERT INTO write_model.policies (id, policy_number, quote_id, business_name, business_type,
                            start_date, end_date, market_id, market_version, issued_at, issued_by, version,
                            persistence_version)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                        """, id, text(p, "policyNumber"), uuid(p, "quoteId"), text(p, "businessName"),
                        text(p, "businessType"), date(p, "startDate"), date(p, "endDate"), text(p, "marketId"),
                        p.get("marketVersion").asInt(), ts(text(p, "issuedAt")), uuid(p, "issuedBy"), version);
                insertVersion(id, 1, p.get("insuredValue"), p.get("annualPremium"), text(p, "currency"),
                        date(p, "startDate"), ts(text(p, "issuedAt")), uuid(p, "issuedBy"), text(p, "reason"));
            }
            case "policy.policy.endorsed" -> {
                insertVersion(id, p.get("versionNumber").asLong(), p.get("newInsuredValue"),
                        p.get("newAnnualPremium"), text(p, "currency"), date(p, "effectiveDate"), occurredAt,
                        uuid(p, "performedBy"), text(p, "reason"));
                bumpPolicy(id, version);
            }
            case "policy.cancellation.scheduled" -> {
                jdbc.update("""
                        INSERT INTO write_model.cancellation_requests (id, policy_id, effective_date, requested_at,
                            requested_by, reason)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """, uuid(p, "cancellationId"), id, date(p, "effectiveDate"), ts(text(p, "requestedAt")),
                        uuid(p, "requestedBy"), text(p, "reason"));
                bumpPolicy(id, version);
            }
            case "policy.endorsement.withdrawn" -> {
                jdbc.update("""
                        UPDATE write_model.policy_versions
                        SET withdrawn_at = ?, withdrawn_by = ?, withdrawal_reason = ?
                        WHERE policy_id = ? AND version_number = ? AND withdrawn_at IS NULL
                        """, ts(text(p, "withdrawnAt")), uuid(p, "withdrawnBy"), text(p, "withdrawalReason"),
                        id, p.get("versionNumber").asLong());
                bumpPolicy(id, version);
            }
            case "policy.cancellation.withdrawn" -> {
                jdbc.update("""
                        UPDATE write_model.cancellation_requests
                        SET withdrawn_at = ?, withdrawn_by = ?, withdrawal_reason = ?
                        WHERE id = ? AND withdrawn_at IS NULL
                        """, ts(text(p, "withdrawnAt")), uuid(p, "withdrawnBy"), text(p, "withdrawalReason"),
                        uuid(p, "cancellationId"));
                bumpPolicy(id, version);
            }
            case "policy.premium.movements.registered" -> {
                for (JsonNode m : p.get("movements")) {
                    var versionNumber = m.get("policyVersionNumber");
                    jdbc.update("""
                            INSERT INTO write_model.premium_movements (id, policy_id, type, amount, currency,
                                effective_date, created_at, performed_by, reason, policy_version_number,
                                cancellation_id, related_movement_id, aggregate_version)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """, uuid(m, "movementId"), id, text(m, "type"), m.get("amount").decimalValue(),
                            text(m, "currency"), date(m, "effectiveDate"), ts(text(m, "createdAt")),
                            uuid(m, "performedBy"), text(m, "reason"),
                            versionNumber == null || versionNumber.isNull() ? null : versionNumber.asLong(),
                            uuid(m, "cancellationId"), uuid(m, "relatedMovementId"), m.get("aggregateVersion").asLong());
                }
            }
            default -> {
                LOG.warn("Ignoring simple backend event {}", routingKey);
                return false;
            }
        }
        queue(e, routingKey, p);
        return true;
    }

    private void insertVersion(UUID policyId, long number, JsonNode insured, JsonNode premium, String currency,
            LocalDate effectiveDate, Timestamp createdAt, UUID createdBy, String reason) {
        jdbc.update("""
                INSERT INTO write_model.policy_versions (policy_id, version_number, insured_value, annual_premium,
                    currency, effective_date, created_at, created_by, reason)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, policyId, number, insured.decimalValue(), premium.decimalValue(), currency, effectiveDate,
                createdAt, createdBy, reason);
    }

    private void bumpPolicy(UUID policyId, long version) {
        jdbc.update("""
                UPDATE write_model.policies SET version = ?, persistence_version = persistence_version + 1
                WHERE id = ?
                """, version, policyId);
    }

    /** Same event id and envelope; the outbox publisher sends it with the canonical routing key. */
    private void queue(JsonNode e, String routingKey, ObjectNode payload) {
        var count = e.get("versionEventCount");
        jdbc.update("""
                INSERT INTO write_model.outbox_messages (event_id, event_type, schema_version, aggregate_type,
                    aggregate_id, aggregate_version, event_sequence, version_event_count, occurred_at,
                    correlation_id, causation_id, routing_key, payload, status, next_attempt_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), 'PENDING', now())
                """, UUID.fromString(e.get("eventId").asString()), e.get("eventType").asString(),
                e.get("schemaVersion").asInt(), e.get("aggregateType").asString(),
                UUID.fromString(e.get("aggregateId").asString()), e.get("aggregateVersion").asLong(),
                e.get("eventSequence").asInt(), count == null || count.isNull() ? null : count.asInt(),
                ts(e.get("occurredAt").asString()), UUID.fromString(e.get("correlationId").asString()),
                UUID.fromString(e.get("causationId").asString()), routingKey, json.writeValueAsString(payload));
    }

    /** Actors unknown here (simple backend users) become the sync user, in rows and re-emitted payloads. */
    private void mapActors(ObjectNode payload) {
        for (String field : ACTOR_FIELDS) {
            if (payload.hasNonNull(field)) {
                payload.put(field, actor(UUID.fromString(payload.get(field).asString())).toString());
            }
        }
        if (payload.has("movements")) {
            payload.get("movements").forEach(m -> mapActors((ObjectNode) m));
        }
    }

    private UUID actor(UUID id) {
        boolean known = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM write_model.users WHERE id = ?)", Boolean.class, id));
        return known ? id : SYNC_USER;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : UUID.fromString(value);
    }

    private static LocalDate date(JsonNode node, String field) {
        return LocalDate.parse(text(node, field));
    }

    private static Timestamp ts(String instant) {
        return Timestamp.from(Instant.parse(instant));
    }
}
