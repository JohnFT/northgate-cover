package com.northgate.insurance.projection.internal.application.models;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Result of processing one event.
 *
 * @param appliedVersions    aggregate versions applied by this call, in order
 * @param missingVersions    versions after the checkpoint with no staged event
 *                           while a later version is staged (bounded list)
 * @param incompleteVersions staged versions after the checkpoint that still
 *                           miss events or sequences
 */
public record ProjectionResult(
        ProjectionConsumer consumer,
        UUID eventId,
        UUID aggregateId,
        long eventAggregateVersion,
        ProjectionOutcome outcome,
        long lastAppliedVersion,
        List<Long> appliedVersions,
        List<Long> missingVersions,
        List<Long> incompleteVersions) {

    public ProjectionResult {
        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");
        Objects.requireNonNull(outcome, "Outcome is required");

        appliedVersions = List.copyOf(appliedVersions);
        missingVersions = List.copyOf(missingVersions);
        incompleteVersions = List.copyOf(incompleteVersions);
    }

    /** True when later versions wait for a missing version or sequence. */
    public boolean hasGaps() {
        return !missingVersions.isEmpty() || !incompleteVersions.isEmpty();
    }
}
