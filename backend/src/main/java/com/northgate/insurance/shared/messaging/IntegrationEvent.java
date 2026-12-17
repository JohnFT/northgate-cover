package com.northgate.insurance.shared.messaging;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable integration event envelope (ADR 0004).
 *
 * <p>
 * Schema versions:
 * <ul>
 * <li><b>1</b> (legacy): no {@code versionEventCount}. Consumers infer the
 * completeness of an aggregate version from a producer-specific manifest.</li>
 * <li><b>2</b> (current): {@code versionEventCount} declares how many
 * integration events the producing transaction emitted for
 * ({@code aggregateId}, {@code aggregateVersion}). Sequences are contiguous
 * from 1 to that count.</li>
 * </ul>
 *
 * <p>
 * A schema-2 event may exist briefly without a count: mappers build it, and the
 * transactional event processor seals it with
 * {@link #withVersionEventCount(int)} once every event of the transaction has
 * been mapped. {@link #isSealed()} tells the two apart; the outbox and every
 * consumer reject unsealed schema-2 events.
 */
public record IntegrationEvent(
        UUID eventId,
        String eventType,
        int schemaVersion,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        int eventSequence,
        Integer versionEventCount,
        Instant occurredAt,
        UUID correlationId,
        UUID causationId,
        String routingKey,
        String payload) {

    /** Legacy envelope without a declared version event count. */
    public static final int LEGACY_SCHEMA_VERSION = 1;

    /** First schema version that declares {@code versionEventCount}. */
    public static final int COUNTED_SCHEMA_VERSION = 2;

    public IntegrationEvent {
        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");
        Objects.requireNonNull(occurredAt, "Occurrence date is required");
        Objects.requireNonNull(correlationId, "Correlation ID is required");
        Objects.requireNonNull(causationId, "Causation ID is required");

        validateRequired(eventType, "Event type");
        validateRequired(aggregateType, "Aggregate type");
        validateRequired(routingKey, "Routing key");
        validateRequired(payload, "Payload");

        if (schemaVersion < 1) {
            throw new IllegalArgumentException(
                    "Schema version must be positive");
        }

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException(
                    "Aggregate version must be positive");
        }

        if (eventSequence < 1) {
            throw new IllegalArgumentException(
                    "Event sequence must be positive");
        }

        if (versionEventCount != null) {
            if (schemaVersion < COUNTED_SCHEMA_VERSION) {
                throw new IllegalArgumentException(
                        "Schema version " + schemaVersion
                                + " does not declare a version event count");
            }

            if (versionEventCount < 1) {
                throw new IllegalArgumentException(
                        "Version event count must be positive");
            }

            if (eventSequence > versionEventCount) {
                throw new IllegalArgumentException(
                        "Event sequence " + eventSequence
                                + " exceeds the version event count " + versionEventCount);
            }
        }
    }

    /** Legacy (schema 1) or not-yet-sealed envelope without a count. */
    public IntegrationEvent(
            UUID eventId,
            String eventType,
            int schemaVersion,
            String aggregateType,
            UUID aggregateId,
            long aggregateVersion,
            int eventSequence,
            Instant occurredAt,
            UUID correlationId,
            UUID causationId,
            String routingKey,
            String payload) {

        this(eventId, eventType, schemaVersion, aggregateType, aggregateId, aggregateVersion,
                eventSequence, null, occurredAt, correlationId, causationId, routingKey, payload);
    }

    /** True for schema-1 events and for schema-2 events carrying their count. */
    public boolean isSealed() {
        return schemaVersion < COUNTED_SCHEMA_VERSION || versionEventCount != null;
    }

    /** True when completeness can be read from the envelope alone. */
    public boolean declaresVersionEventCount() {
        return versionEventCount != null;
    }

    public IntegrationEvent withVersionEventCount(int count) {
        return new IntegrationEvent(eventId, eventType, schemaVersion, aggregateType, aggregateId,
                aggregateVersion, eventSequence, count, occurredAt, correlationId, causationId,
                routingKey, payload);
    }

    private static void validateRequired(
            String value,
            String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " is required");
        }
    }
}
