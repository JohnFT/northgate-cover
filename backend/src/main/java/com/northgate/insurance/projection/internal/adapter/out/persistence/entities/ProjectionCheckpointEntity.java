package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.UUID;

/** Row of {@code read_model.projection_checkpoints} (JDBC-mapped, adapter only). */
public record ProjectionCheckpointEntity(
        String consumerName,
        String aggregateType,
        UUID aggregateId,
        long lastAppliedVersion,
        UUID lastAppliedEventId,
        Instant lastAppliedAt,
        Instant createdAt,
        Instant updatedAt) {
}
