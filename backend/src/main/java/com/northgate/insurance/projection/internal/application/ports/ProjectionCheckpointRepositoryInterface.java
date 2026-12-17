package com.northgate.insurance.projection.internal.application.ports;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.ProjectionCheckpoint;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;

/** Per-aggregate projection checkpoints ({@code projection_checkpoints}). */
public interface ProjectionCheckpointRepositoryInterface {

    /**
     * Creates the checkpoint at version 0 if absent, then locks it
     * ({@code SELECT ... FOR UPDATE}) until the caller's transaction ends.
     * This serializes all projection work for one aggregate and consumer
     * across threads and instances.
     *
     * @throws IllegalStateException without an active transaction
     */
    ProjectionCheckpoint lock(
            ProjectionConsumer consumer,
            UUID aggregateId,
            Instant now);

    Optional<ProjectionCheckpoint> find(
            ProjectionConsumer consumer,
            UUID aggregateId);

    /**
     * Advances a locked checkpoint by exactly one version.
     *
     * @throws com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException
     *                               if the stored checkpoint is not at
     *                               {@code current.lastAppliedVersion()}
     */
    ProjectionCheckpoint advance(
            ProjectionCheckpoint current,
            UUID lastEventId,
            Instant appliedAt);
}
