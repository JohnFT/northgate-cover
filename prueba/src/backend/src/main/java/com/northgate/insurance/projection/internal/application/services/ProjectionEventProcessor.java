package com.northgate.insurance.projection.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.InboxDisposition;
import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.projection.internal.application.models.ProjectionCheckpoint;
import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionOutcome;
import com.northgate.insurance.projection.internal.application.models.ProjectionResult;
import com.northgate.insurance.projection.internal.application.models.VersionCompleteness;
import com.northgate.insurance.projection.internal.application.ordering.VersionCompletenessPolicyInterface;
import com.northgate.insurance.projection.internal.application.ordering.VersionGapAnalyzer;
import com.northgate.insurance.projection.internal.application.ordering.VersionGapReport;
import com.northgate.insurance.projection.internal.application.ports.ProcessedEventRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.ProjectionCheckpointRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;
import com.northgate.insurance.projection.internal.application.ports.StagedEventRepositoryInterface;
import com.northgate.insurance.projection.internal.application.projectors.AggregateVersionProjectorInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Idempotent, order-tolerant projection of integration events (ADR 0003).
 *
 * <p>
 * One call is one READ_COMMITTED transaction owned by this service:
 * <ol>
 * <li>Lock the (consumer, aggregate) checkpoint. Every event of the
 * aggregate for this consumer is serialized here, on every instance.</li>
 * <li>Classify: version already applied → STALE, otherwise ACCEPTED.</li>
 * <li>Register in the inbox ({@code INSERT ... ON CONFLICT DO NOTHING}).
 * Not inserted → DUPLICATE, nothing else happens.</li>
 * <li>STALE stops here (recorded, read model untouched).</li>
 * <li>Stage the event in its (version, sequence) slot. A slot taken by a
 * different event is a contract violation.</li>
 * <li>Drain: while the next version after the checkpoint is complete,
 * apply it through the projector, delete its staged events and advance
 * the checkpoint by one.</li>
 * <li>Report missing and incomplete versions.</li>
 * </ol>
 * Everything commits together or not at all: an exception rolls back the
 * inbox record, the staged event and every applied version, so a failed
 * projection never marks an event as processed and never exposes part of an
 * aggregate version.
 */
public final class ProjectionEventProcessor implements ProjectionEventProcessorInterface {

    private final ProcessedEventRepositoryInterface processedEvents;

    private final ProjectionCheckpointRepositoryInterface checkpoints;

    private final StagedEventRepositoryInterface stagedEvents;

    private final Map<ProjectionConsumer, VersionCompletenessPolicyInterface> policies;

    private final Map<ProjectionConsumer, AggregateVersionProjectorInterface> projectors;

    private final VersionGapAnalyzer gapAnalyzer = new VersionGapAnalyzer();

    private final TransactionTemplate transactionTemplate;

    private final Clock clock;

    public ProjectionEventProcessor(
            ProcessedEventRepositoryInterface processedEvents,
            ProjectionCheckpointRepositoryInterface checkpoints,
            StagedEventRepositoryInterface stagedEvents,
            List<VersionCompletenessPolicyInterface> policies,
            List<AggregateVersionProjectorInterface> projectors,
            PlatformTransactionManager transactionManager,
            Clock clock) {

        this.processedEvents = Objects.requireNonNull(processedEvents);
        this.checkpoints = Objects.requireNonNull(checkpoints);
        this.stagedEvents = Objects.requireNonNull(stagedEvents);
        this.clock = Objects.requireNonNull(clock);

        this.policies = index(policies, VersionCompletenessPolicyInterface::consumer);
        this.projectors = index(projectors, AggregateVersionProjectorInterface::consumer);

        if (!this.policies.keySet().equals(this.projectors.keySet())) {
            throw new IllegalArgumentException("Every consumer needs a completeness policy and a projector");
        }

        this.transactionTemplate = new TransactionTemplate(Objects.requireNonNull(transactionManager));
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    @Override
    public ProjectionResult process(ProjectionConsumer consumer, IntegrationEvent event) {

        Objects.requireNonNull(consumer, "Consumer is required");
        Objects.requireNonNull(event, "Event is required");

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(
                    "Projection processing owns its transaction and must not join another one");
        }

        if (!policies.containsKey(consumer)) {
            throw new IllegalArgumentException("No projection registered for " + consumer);
        }

        // Rejects unsupported contracts before anything is written.
        ProjectedEventKind.resolve(consumer, event);

        return transactionTemplate.execute(status -> processInTransaction(consumer, event));
    }

    private ProjectionResult processInTransaction(ProjectionConsumer consumer, IntegrationEvent event) {

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);

        ProjectionCheckpoint checkpoint = checkpoints.lock(consumer, event.aggregateId(), now);

        InboxDisposition disposition = checkpoint.hasApplied(event.aggregateVersion())
                ? InboxDisposition.STALE
                : InboxDisposition.ACCEPTED;

        if (!processedEvents.register(consumer, event, disposition, now)) {
            return result(consumer, event, ProjectionOutcome.DUPLICATE, checkpoint, List.of(), VersionGapReport.none());
        }

        if (disposition == InboxDisposition.STALE) {
            return result(consumer, event, ProjectionOutcome.STALE, checkpoint, List.of(), VersionGapReport.none());
        }

        if (!stagedEvents.stage(consumer, event, now)) {
            throw new ProjectionIntegrityException(
                    "Aggregate " + event.aggregateId() + " version " + event.aggregateVersion()
                            + " sequence " + event.eventSequence() + " is already taken by another event");
        }

        VersionCompletenessPolicyInterface policy = policies.get(consumer);
        AggregateVersionProjectorInterface projector = projectors.get(consumer);

        rejectInvalidVersion(consumer, event, policy);

        List<Long> applied = new ArrayList<>();

        while (true) {
            long next = checkpoint.nextVersion();

            List<IntegrationEvent> events = stagedEvents.findVersion(consumer, event.aggregateId(), next);

            VersionCompleteness completeness = policy.evaluate(next, events);

            if (completeness.isInvalid()) {
                throw new ProjectionIntegrityException(
                        "Aggregate " + event.aggregateId() + " version " + next + ": " + completeness.reason());
            }

            if (!completeness.isComplete()) {
                break;
            }

            projector.apply(next, events, now);

            stagedEvents.deleteVersion(consumer, event.aggregateId(), next);

            checkpoint = checkpoints.advance(checkpoint, events.getLast().eventId(), now);

            applied.add(next);
        }

        VersionGapReport gaps = gapAnalyzer.analyze(
                checkpoint.lastAppliedVersion(),
                stagedEvents.findAll(consumer, event.aggregateId()),
                policy);

        ProjectionOutcome outcome = applied.isEmpty() ? ProjectionOutcome.STAGED : ProjectionOutcome.APPLIED;

        return result(consumer, event, outcome, checkpoint, applied, gaps);
    }

    /**
     * Fails early when the event's own version can never become complete,
     * instead of leaving it staged until the versions before it arrive.
     */
    private void rejectInvalidVersion(
            ProjectionConsumer consumer,
            IntegrationEvent event,
            VersionCompletenessPolicyInterface policy) {

        List<IntegrationEvent> versionEvents = stagedEvents.findVersion(
                consumer, event.aggregateId(), event.aggregateVersion());

        VersionCompleteness completeness = policy.evaluate(event.aggregateVersion(), versionEvents);

        if (completeness.isInvalid()) {
            throw new ProjectionIntegrityException(
                    "Aggregate " + event.aggregateId() + " version " + event.aggregateVersion()
                            + ": " + completeness.reason());
        }
    }

    private static ProjectionResult result(
            ProjectionConsumer consumer,
            IntegrationEvent event,
            ProjectionOutcome outcome,
            ProjectionCheckpoint checkpoint,
            List<Long> applied,
            VersionGapReport gaps) {

        return new ProjectionResult(
                consumer,
                event.eventId(),
                event.aggregateId(),
                event.aggregateVersion(),
                outcome,
                checkpoint.lastAppliedVersion(),
                applied,
                gaps.missingVersions(),
                gaps.incompleteVersions());
    }

    private static <T> Map<ProjectionConsumer, T> index(
            List<T> components,
            Function<T, ProjectionConsumer> consumerOf) {

        Objects.requireNonNull(components, "Components are required");

        Map<ProjectionConsumer, T> indexed = new EnumMap<>(ProjectionConsumer.class);

        for (T component : components) {
            if (indexed.put(consumerOf.apply(component), component) != null) {
                throw new IllegalArgumentException("Duplicate component for " + consumerOf.apply(component));
            }
        }

        return indexed;
    }
}
