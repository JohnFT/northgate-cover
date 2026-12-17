package com.northgate.insurance.operations.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.platform.api.interfaces.IntegrationEventHistoryInterface;
import com.northgate.insurance.platform.api.models.outbox.EventHistoryPosition;
import com.northgate.insurance.projection.api.ProjectionAdministrationInterface;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Rebuilds the CQRS read model from the outbox event history (ADR 0004,
 * "Projection rebuild").
 *
 * <ol>
 * <li>Append an audit record (actor, reason, time) and commit it.</li>
 * <li>Truncate the read model, inbox, checkpoints and staging.</li>
 * <li>Replay every recorded integration event in (occurredAt, eventId)
 * order through the same idempotent, order-tolerant processor as the
 * listeners. Events no projection consumes are skipped.</li>
 * </ol>
 *
 * <p>
 * Safe with live consumers: a message delivered during the rebuild is either
 * applied first and later reported as DUPLICATE, or reported as DUPLICATE
 * itself; out-of-order versions are staged. Until the replay finishes,
 * queries may return partial data. One rebuild per instance at a time;
 * across instances, operators must run it from one instance.
 */
public class ProjectionRebuildService {

    public static final String AUDIT_AGGREGATE_TYPE = "READ_MODEL";

    public static final String AUDIT_ACTION = "READ_MODEL_REBUILD_REQUESTED";

    private static final int PAGE_SIZE = 500;

    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectionRebuildService.class);

    private final IntegrationEventHistoryInterface history;

    private final ProjectionAdministrationInterface projections;

    private final AuditRepositoryInterface auditRepository;

    private final TransactionTemplate transactionTemplate;

    private final Clock clock;

    private final AtomicBoolean running = new AtomicBoolean();

    public ProjectionRebuildService(
            IntegrationEventHistoryInterface history,
            ProjectionAdministrationInterface projections,
            AuditRepositoryInterface auditRepository,
            PlatformTransactionManager transactionManager,
            Clock clock) {

        this.history = Objects.requireNonNull(history);
        this.projections = Objects.requireNonNull(projections);
        this.auditRepository = Objects.requireNonNull(auditRepository);
        this.transactionTemplate = new TransactionTemplate(Objects.requireNonNull(transactionManager));
        this.clock = Objects.requireNonNull(clock);
    }

    public RebuildReport rebuild(UUID actorId, String reason) {

        Objects.requireNonNull(actorId, "Actor is required");

        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(
                    ErrorCode.CONCURRENT_MODIFICATION,
                    "A read model rebuild is already running on this instance");
        }

        try {
            UUID rebuildId = UUID.randomUUID();
            Instant startedAt = clock.instant();

            transactionTemplate.executeWithoutResult(status -> auditRepository.append(new AuditEvent(
                    UUID.randomUUID(),
                    AUDIT_AGGREGATE_TYPE,
                    rebuildId,
                    1,
                    AUDIT_ACTION,
                    actorId.toString(),
                    reason,
                    startedAt,
                    Map.of("rebuildId", rebuildId.toString()))));

            LOGGER.warn("Read model rebuild {} started by {}", rebuildId, actorId);

            projections.resetReadModel();

            long read = 0;
            long replayed = 0;
            long skipped = 0;
            EventHistoryPosition position = null;

            while (true) {
                List<IntegrationEvent> page = history.readAfter(position, PAGE_SIZE);

                if (page.isEmpty()) {
                    break;
                }

                for (IntegrationEvent event : page) {
                    read++;

                    if (projections.replay(event).isPresent()) {
                        replayed++;
                    } else {
                        skipped++;
                    }
                }

                position = EventHistoryPosition.of(page.getLast());
            }

            int stalled = projections.findStalled(100).size();

            LOGGER.warn("Read model rebuild {} finished: {} events read, {} replayed, {} skipped",
                    rebuildId, read, replayed, skipped);

            return new RebuildReport(rebuildId, startedAt, clock.instant(), read, replayed, skipped, stalled);

        } finally {
            running.set(false);
        }
    }

    /**
     * @param stalledAggregates aggregates still waiting for a missing event
     *                          (reported once the stalled threshold elapses)
     */
    public record RebuildReport(
            UUID rebuildId,
            Instant startedAt,
            Instant finishedAt,
            long eventsRead,
            long eventsReplayed,
            long eventsSkipped,
            int stalledAggregates) {
    }
}
