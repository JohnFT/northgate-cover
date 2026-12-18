package com.northgate.insurance.projection.internal.application.ports;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.StalledAggregate;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Durable staging of accepted events whose aggregate version is not applied
 * yet ({@code projection_staged_events}).
 */
public interface StagedEventRepositoryInterface {

    /**
     * Stages the event in its (aggregate version, sequence) slot.
     *
     * @return false if the slot is already taken by another event
     * @throws IllegalStateException without an active transaction
     */
    boolean stage(
            ProjectionConsumer consumer,
            IntegrationEvent event,
            Instant stagedAt);

    /** Staged events of one version, ordered by event sequence. */
    List<IntegrationEvent> findVersion(
            ProjectionConsumer consumer,
            UUID aggregateId,
            long aggregateVersion);

    /** All staged events of the aggregate, ordered by version and sequence. */
    List<IntegrationEvent> findAll(
            ProjectionConsumer consumer,
            UUID aggregateId);

    /** Deletes the staged events of an applied version. */
    int deleteVersion(
            ProjectionConsumer consumer,
            UUID aggregateId,
            long aggregateVersion);

    /**
     * Aggregates with events staged before {@code stagedBefore}, oldest first.
     * Intended for monitoring and alerting on missing versions.
     */
    List<StalledAggregate> findStalled(
            ProjectionConsumer consumer,
            Instant stagedBefore,
            int limit);
}
