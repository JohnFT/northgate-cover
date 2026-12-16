package com.northgate.insurance.shared.messaging;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record IntegrationEvent(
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