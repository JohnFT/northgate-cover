package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.UUID;

/** Row of {@code read_model.projection_staged_events} (JDBC-mapped, adapter only). */
public record StagedEventEntity(
        String consumerName,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        int eventSequence,
        Integer versionEventCount,
        UUID eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        UUID correlationId,
        UUID causationId,
        String routingKey,
        String payload,
        Instant stagedAt) {
}
