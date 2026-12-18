package com.northgate.insurance.projection.internal.application.models;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Identifies the aggregate version a read model row reflects.
 *
 * @param lastEventId the last event (highest sequence) of that version
 */
public record VersionStamp(
        long aggregateVersion,
        UUID lastEventId,
        Instant projectedAt) {

    public VersionStamp {
        Objects.requireNonNull(lastEventId, "Last event ID is required");
        Objects.requireNonNull(projectedAt, "Projection time is required");

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException("Aggregate version must be positive");
        }
    }

    public long previousVersion() {
        return aggregateVersion - 1;
    }
}
