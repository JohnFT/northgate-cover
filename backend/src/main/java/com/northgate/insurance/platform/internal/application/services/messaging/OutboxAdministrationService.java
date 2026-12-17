package com.northgate.insurance.platform.internal.application.services.messaging;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.platform.api.interfaces.OutboxAdministrationInterface;
import com.northgate.insurance.platform.api.models.outbox.OutboxMessageSummary;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayRequest;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayResult;
import com.northgate.insurance.platform.api.models.outbox.OutboxStatusSummary;
import com.northgate.insurance.platform.internal.application.models.messaging.FailedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.ReplayedOutboxMessage;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.shared.audit.AuditEvent;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Outbox inspection and authorized manual replay (ADR 0004).
 *
 * <p>
 * Replay policy: only FAILED messages whose route has an integration
 * consumer ({@link OutboxReplayPolicy}: audit-only user and identity events,
 * including rows retired by V23, are rejected with
 * OUTBOX_MESSAGE_NOT_REPLAYABLE); the event id and the immutable event
 * content are preserved (enforced by a database trigger); attempts restart
 * at 0 so the configured retry budget applies again; the message is
 * available immediately. The state change and an immutable audit record
 * (actor, time, reason, previous attempts and error) commit in one
 * READ_COMMITTED transaction. Nothing is ever deleted.
 */
public class OutboxAdministrationService implements OutboxAdministrationInterface {

    public static final String AUDIT_AGGREGATE_TYPE = "OUTBOX_MESSAGE";

    public static final String AUDIT_ACTION_REPLAYED = "OUTBOX_MESSAGE_REPLAYED";

    public static final int MAX_LIST_LIMIT = 200;

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxAdministrationService.class);

    private final OutboxPublicationRepositoryInterface repository;

    private final AuditRepositoryInterface auditRepository;

    private final OutboxMetricsInterface metrics;

    private final TransactionTemplate transactionTemplate;

    private final Clock clock;

    private final boolean publisherEnabled;

    public OutboxAdministrationService(
            OutboxPublicationRepositoryInterface repository,
            AuditRepositoryInterface auditRepository,
            OutboxMetricsInterface metrics,
            PlatformTransactionManager transactionManager,
            Clock clock,
            boolean publisherEnabled) {

        this.repository = Objects.requireNonNull(repository);
        this.auditRepository = Objects.requireNonNull(auditRepository);
        this.metrics = Objects.requireNonNull(metrics);
        this.clock = Objects.requireNonNull(clock);
        this.publisherEnabled = publisherEnabled;

        this.transactionTemplate = new TransactionTemplate(Objects.requireNonNull(transactionManager));
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public OutboxStatusSummary status() {

        OutboxStatistics statistics = repository.statistics();

        return new OutboxStatusSummary(
                statistics.pending(),
                statistics.processing(),
                statistics.published(),
                statistics.failed(),
                statistics.oldestUnpublishedOccurredAt(),
                publisherEnabled);
    }

    @Override
    public List<OutboxMessageSummary> findFailed(int limit) {

        if (limit < 1 || limit > MAX_LIST_LIMIT) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Limit must be between 1 and " + MAX_LIST_LIMIT);
        }

        return repository.findFailed(limit)
                .stream()
                .map(message -> new OutboxMessageSummary(
                        message.eventId(),
                        message.eventType(),
                        message.schemaVersion(),
                        message.aggregateType(),
                        message.aggregateId(),
                        message.aggregateVersion(),
                        message.eventSequence(),
                        message.routingKey(),
                        message.occurredAt(),
                        message.correlationId(),
                        message.attempts(),
                        message.lastError(),
                        OutboxReplayPolicy.isReplayable(message.routingKey(), message.lastError())))
                .toList();
    }

    @Override
    public OutboxReplayResult replay(OutboxReplayRequest request) {

        Objects.requireNonNull(request, "Replay request is required");

        OutboxReplayResult result = transactionTemplate.execute(status -> {

            FailedOutboxMessage failed = repository.lockFailed(request.eventId())
                    .orElseThrow(() -> notFailed(request.eventId()));

            OutboxReplayPolicy.rejectionReason(failed.routingKey(), failed.lastError())
                    .ifPresent(reason -> {
                        throw new BusinessException(
                                ErrorCode.OUTBOX_MESSAGE_NOT_REPLAYABLE,
                                reason,
                                Map.of("eventId", failed.eventId().toString(),
                                        "routingKey", failed.routingKey()));
                    });

            ReplayedOutboxMessage replayed = repository.replayFailed(request.eventId())
                    .orElseThrow(() -> notFailed(request.eventId()));

            Instant now = clock.instant();

            AuditEvent audit = new AuditEvent(
                    UUID.randomUUID(),
                    AUDIT_AGGREGATE_TYPE,
                    replayed.eventId(),
                    Math.max(1, replayed.persistenceVersion()),
                    AUDIT_ACTION_REPLAYED,
                    request.actorId().toString(),
                    request.reason(),
                    now,
                    metadata(replayed));

            auditRepository.append(audit);

            return new OutboxReplayResult(
                    replayed.eventId(),
                    replayed.eventType(),
                    replayed.routingKey(),
                    replayed.previousAttempts(),
                    replayed.previousError(),
                    audit.eventId(),
                    now);
        });

        metrics.recordReplay();

        LOGGER.info("Outbox message {} ({}) replayed by {} after {} attempts",
                result.eventId(), result.eventType(), request.actorId(), result.previousAttempts());

        return result;
    }

    private static BusinessException notFailed(UUID eventId) {

        return new BusinessException(
                ErrorCode.OUTBOX_MESSAGE_NOT_FAILED,
                "Outbox message " + eventId + " does not exist or is not FAILED",
                Map.of("eventId", eventId.toString()));
    }

    private static Map<String, String> metadata(ReplayedOutboxMessage replayed) {

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("eventType", replayed.eventType());
        metadata.put("routingKey", replayed.routingKey());
        metadata.put("originalAggregateType", replayed.aggregateType());
        metadata.put("originalAggregateId", replayed.aggregateId().toString());
        metadata.put("originalAggregateVersion", Long.toString(replayed.aggregateVersion()));
        metadata.put("correlationId", replayed.correlationId().toString());
        metadata.put("previousAttempts", Integer.toString(replayed.previousAttempts()));

        if (replayed.previousError() != null) {
            metadata.put("previousError", replayed.previousError());
        }

        return metadata;
    }
}
