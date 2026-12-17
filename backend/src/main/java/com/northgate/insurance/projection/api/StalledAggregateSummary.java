package com.northgate.insurance.projection.api;

import java.time.Instant;
import java.util.UUID;

/** An aggregate blocked by a missing version or event sequence. */
public record StalledAggregateSummary(
        String consumer,
        UUID aggregateId,
        long lastAppliedVersion,
        long lowestStagedVersion,
        long highestStagedVersion,
        int stagedEventCount,
        Instant oldestStagedAt) {
}
