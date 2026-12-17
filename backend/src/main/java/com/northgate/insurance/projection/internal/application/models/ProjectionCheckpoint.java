package com.northgate.insurance.projection.internal.application.models;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Last aggregate version fully applied to the read model by one consumer.
 * Version 0 means nothing has been applied yet.
 */
public record ProjectionCheckpoint(
        ProjectionConsumer consumer,
        UUID aggregateId,
        long lastAppliedVersion,
        UUID lastAppliedEventId,
        Instant lastAppliedAt) {

    public ProjectionCheckpoint {
        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");

        if (lastAppliedVersion < 0) {
            throw new IllegalArgumentException("Last applied version cannot be negative");
        }

        if ((lastAppliedVersion == 0) != (lastAppliedEventId == null)
                || (lastAppliedEventId == null) != (lastAppliedAt == null)) {
            throw new IllegalArgumentException("Inconsistent checkpoint state");
        }
    }

    public long nextVersion() {
        return Math.incrementExact(lastAppliedVersion);
    }

    public boolean hasApplied(long aggregateVersion) {
        return aggregateVersion <= lastAppliedVersion;
    }
}
