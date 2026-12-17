package com.northgate.insurance.projection.internal.application.models;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An aggregate whose staged events have been waiting since
 * {@code oldestStagedAt}: a missing version or sequence blocks it.
 */
public record StalledAggregate(
        ProjectionConsumer consumer,
        UUID aggregateId,
        long lastAppliedVersion,
        long lowestStagedVersion,
        long highestStagedVersion,
        int stagedEventCount,
        Instant oldestStagedAt) {

    public StalledAggregate {
        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");
        Objects.requireNonNull(oldestStagedAt, "Oldest staging time is required");
    }
}
