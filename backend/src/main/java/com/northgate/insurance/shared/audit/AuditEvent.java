package com.northgate.insurance.shared.audit;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record AuditEvent(
        UUID eventId,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        String action,
        String performedBy,
        String reason,
        Instant occurredAt,
        Map<String, String> metadata) {
    public AuditEvent {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(aggregateType);
        Objects.requireNonNull(aggregateId);
        Objects.requireNonNull(action);
        Objects.requireNonNull(occurredAt);

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException(
                    "Aggregate version must be positive");
        }

        metadata = Map.copyOf(
                Objects.requireNonNull(metadata));
    }
}