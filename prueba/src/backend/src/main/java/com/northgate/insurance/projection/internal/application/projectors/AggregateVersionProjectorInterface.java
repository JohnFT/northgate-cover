package com.northgate.insurance.projection.internal.application.projectors;

import java.time.Instant;
import java.util.List;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Applies one complete aggregate version to the read model. Called only
 * inside the projection transaction, only for the version right after the
 * checkpoint, and only once the completeness policy reports COMPLETE.
 * Implementations never read write model state and never recalculate
 * business amounts: every value comes from the events.
 */
public interface AggregateVersionProjectorInterface {

    ProjectionConsumer consumer();

    /**
     * @param events every event of the version, ordered by sequence
     */
    void apply(long aggregateVersion, List<IntegrationEvent> events, Instant projectedAt);
}
