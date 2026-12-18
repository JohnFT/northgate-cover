package com.northgate.insurance.projection.internal.application.services;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.projection.api.ProjectionAdministrationInterface;
import com.northgate.insurance.projection.api.ProjectionCheckpointSummary;
import com.northgate.insurance.projection.api.ProjectionReplayOutcome;
import com.northgate.insurance.projection.api.StalledAggregateSummary;
import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionResult;
import com.northgate.insurance.projection.internal.application.ports.ProjectionCheckpointRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;
import com.northgate.insurance.projection.internal.application.ports.ReadModelMaintenanceInterface;
import com.northgate.insurance.projection.internal.application.ports.StagedEventRepositoryInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Implements the projection operational API on top of the existing ports. */
public final class ProjectionAdministrationService implements ProjectionAdministrationInterface {

    public static final int MAX_LIMIT = 500;

    private final ProjectionEventProcessorInterface processor;

    private final StagedEventRepositoryInterface stagedEvents;

    private final ProjectionCheckpointRepositoryInterface checkpoints;

    private final ReadModelMaintenanceInterface maintenance;

    private final Clock clock;

    private final Duration stalledThreshold;

    public ProjectionAdministrationService(
            ProjectionEventProcessorInterface processor,
            StagedEventRepositoryInterface stagedEvents,
            ProjectionCheckpointRepositoryInterface checkpoints,
            ReadModelMaintenanceInterface maintenance,
            Clock clock,
            Duration stalledThreshold) {

        this.processor = Objects.requireNonNull(processor);
        this.stagedEvents = Objects.requireNonNull(stagedEvents);
        this.checkpoints = Objects.requireNonNull(checkpoints);
        this.maintenance = Objects.requireNonNull(maintenance);
        this.clock = Objects.requireNonNull(clock);
        this.stalledThreshold = Objects.requireNonNull(stalledThreshold);
    }

    @Override
    public List<StalledAggregateSummary> findStalled(int limit) {

        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limit must be between 1 and " + MAX_LIMIT);
        }

        var threshold = clock.instant().minus(stalledThreshold);

        List<StalledAggregateSummary> stalled = new ArrayList<>();

        for (ProjectionConsumer consumer : ProjectionConsumer.values()) {
            stagedEvents.findStalled(consumer, threshold, limit)
                    .forEach(aggregate -> stalled.add(new StalledAggregateSummary(
                            consumer.consumerName(),
                            aggregate.aggregateId(),
                            aggregate.lastAppliedVersion(),
                            aggregate.lowestStagedVersion(),
                            aggregate.highestStagedVersion(),
                            aggregate.stagedEventCount(),
                            aggregate.oldestStagedAt())));
        }

        return stalled.stream()
                .sorted(Comparator.comparing(StalledAggregateSummary::oldestStagedAt))
                .limit(limit)
                .toList();
    }

    @Override
    public List<ProjectionCheckpointSummary> findCheckpoints(UUID aggregateId) {

        Objects.requireNonNull(aggregateId, "Aggregate ID is required");

        return Arrays.stream(ProjectionConsumer.values())
                .flatMap(consumer -> checkpoints.find(consumer, aggregateId).stream())
                .map(checkpoint -> new ProjectionCheckpointSummary(
                        checkpoint.consumer().consumerName(),
                        checkpoint.aggregateId(),
                        checkpoint.lastAppliedVersion(),
                        checkpoint.lastAppliedEventId(),
                        checkpoint.lastAppliedAt()))
                .toList();
    }

    @Override
    public Optional<ProjectionReplayOutcome> replay(IntegrationEvent event) {

        Objects.requireNonNull(event, "Event is required");

        return consumerOf(event).map(consumer -> {
            ProjectionResult result = processor.process(consumer, event);

            return new ProjectionReplayOutcome(
                    consumer.consumerName(),
                    result.eventId(),
                    result.outcome().name(),
                    result.lastAppliedVersion(),
                    result.missingVersions());
        });
    }

    @Override
    public void resetReadModel() {
        maintenance.truncateAll();
    }

    /** The consumer whose contracts include the event's routing key. */
    private static Optional<ProjectionConsumer> consumerOf(IntegrationEvent event) {
        return Arrays.stream(ProjectedEventKind.values())
                .filter(kind -> kind.routingKey().equals(event.routingKey()))
                .map(ProjectedEventKind::consumer)
                .findFirst();
    }
}
