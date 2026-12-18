package com.northgate.insurance.projection.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Projection monitoring and recovery operations. */
public interface ProjectionAdministrationInterface {

    /**
     * Aggregates whose staged events have waited longer than the configured
     * stalled threshold (a version or sequence is missing), oldest first,
     * across all projection consumers.
     */
    List<StalledAggregateSummary> findStalled(int limit);

    /** Checkpoint of one aggregate in every consumer that tracks it. */
    List<ProjectionCheckpointSummary> findCheckpoints(UUID aggregateId);

    /**
     * Feeds one integration event into the projection that consumes it,
     * through the same idempotent processor as the message listeners.
     * Duplicates are reported, never applied twice.
     *
     * @return empty if no projection consumes the event (for example user
     *         or identity events)
     */
    Optional<ProjectionReplayOutcome> replay(IntegrationEvent event);

    /**
     * Empties every read model, inbox, checkpoint and staging table in one
     * statement, before a rebuild. Destructive; queries return no data until
     * the rebuild has replayed the event history.
     */
    void resetReadModel();
}
