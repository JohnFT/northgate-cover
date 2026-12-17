package com.northgate.insurance.projection.api;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/** Last fully applied aggregate version of one aggregate in one consumer. */
public record ProjectionCheckpointSummary(
        String consumer,
        UUID aggregateId,
        long lastAppliedVersion,
        @Schema(nullable = true) UUID lastAppliedEventId,
        @Schema(nullable = true) Instant lastAppliedAt) {
}
