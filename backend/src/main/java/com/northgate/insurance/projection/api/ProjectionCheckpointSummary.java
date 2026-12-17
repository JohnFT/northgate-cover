package com.northgate.insurance.projection.api;

import java.time.Instant;
import java.util.UUID;

/** Last fully applied aggregate version of one aggregate in one consumer. */
public record ProjectionCheckpointSummary(
        String consumer,
        UUID aggregateId,
        long lastAppliedVersion,
        UUID lastAppliedEventId,
        Instant lastAppliedAt) {
}
