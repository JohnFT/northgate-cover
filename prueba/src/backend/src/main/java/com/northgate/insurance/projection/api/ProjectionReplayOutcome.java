package com.northgate.insurance.projection.api;

import java.util.List;
import java.util.UUID;

/**
 * Result of replaying one event.
 *
 * @param outcome APPLIED, STAGED, DUPLICATE or STALE
 */
public record ProjectionReplayOutcome(
        String consumer,
        UUID eventId,
        String outcome,
        long lastAppliedVersion,
        List<Long> missingVersions) {

    public ProjectionReplayOutcome {
        missingVersions = List.copyOf(missingVersions);
    }
}
