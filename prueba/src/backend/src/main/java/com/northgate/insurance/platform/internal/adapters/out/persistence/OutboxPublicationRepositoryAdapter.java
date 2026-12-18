package com.northgate.insurance.platform.internal.adapters.out.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.OutboxMessageEntity;
import com.northgate.insurance.platform.internal.adapters.out.persistence.enums.OutboxStatus;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxJpaRepository;
import com.northgate.insurance.platform.internal.application.models.messaging.ClaimedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.FailedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.ReplayedOutboxMessage;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;

/**
 * JPA implementation of the publication state machine.
 *
 * <p>
 * Every public method is its own READ_COMMITTED transaction that commits
 * before the method returns, so no database transaction is ever open while
 * the publisher talks to RabbitMQ. The current time is read from the clock
 * after the row locks are acquired.
 *
 * <p>
 * Clock assumption: leases are compared against each instance's clock, so
 * instances must be NTP-synchronized. The lease (30 s by default) is several
 * orders of magnitude above normal clock skew; a skew close to the lease
 * duration would only cause an early reclaim and a duplicate publication,
 * which consumers deduplicate.
 */
@Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
public class OutboxPublicationRepositoryAdapter
        implements OutboxPublicationRepositoryInterface {

    private final OutboxJpaRepository repository;
    private final Clock clock;

    public OutboxPublicationRepositoryAdapter(
            OutboxJpaRepository repository,
            Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public Optional<ClaimedOutboxMessage> claimNext(
            Duration leaseDuration,
            int maxAttempts,
            Instant dueBy) {

        Objects.requireNonNull(leaseDuration);
        Objects.requireNonNull(dueBy);
        requirePositive(maxAttempts, "Maximum attempts");

        Instant now = clock.instant();

        return repository.findAvailableMessagesForUpdate(now, dueBy.isAfter(now) ? now : dueBy, 1, maxAttempts)
                .stream()
                .findFirst()
                .map(message -> {
                    // Re-read the clock after the lock: the claim and its lease
                    // start when the row is actually owned.
                    Instant claimedAt = clock.instant();

                    UUID claimToken = message.claim(claimedAt, leaseDuration);

                    return new ClaimedOutboxMessage(
                            message.toIntegrationEvent(),
                            claimToken,
                            message.getAttempts(),
                            message.getLockedUntil());
                });
    }

    @Override
    public boolean markAsPublished(
            UUID eventId,
            UUID claimToken) {
        return updateClaimedMessage(
                eventId,
                claimToken,
                (message, now) -> message.markAsPublished(claimToken, now));
    }

    @Override
    public boolean scheduleRetry(
            UUID eventId,
            UUID claimToken,
            Duration retryDelay,
            String error) {

        Objects.requireNonNull(retryDelay);

        if (retryDelay.isNegative() || retryDelay.isZero()) {
            throw new IllegalArgumentException(
                    "Retry delay must be positive");
        }

        return updateClaimedMessage(
                eventId,
                claimToken,
                (message, now) -> message.scheduleRetry(
                        claimToken,
                        now,
                        now.plus(retryDelay),
                        error));
    }

    @Override
    public boolean markAsFailed(
            UUID eventId,
            UUID claimToken,
            String error) {
        return updateClaimedMessage(
                eventId,
                claimToken,
                (message, now) -> message.markAsFailed(claimToken, now, error));
    }

    @Override
    public int failExhaustedMessages(
            int maxAttempts,
            int batchSize) {

        requirePositive(maxAttempts, "Maximum attempts");
        requirePositive(batchSize, "Batch size");

        List<OutboxMessageEntity> messages = repository.findExhaustedMessagesForUpdate(
                clock.instant(),
                maxAttempts,
                batchSize);

        Instant now = clock.instant();

        messages.forEach(message -> message.failExhaustedAttempts(
                now,
                maxAttempts));

        return messages.size();
    }

    /**
     * Requires the caller's transaction (MANDATORY, not REQUIRES_NEW) so that the
     * state change and the replay audit record commit together.
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY, isolation = Isolation.READ_COMMITTED)
    public Optional<ReplayedOutboxMessage> replayFailed(UUID eventId) {

        Objects.requireNonNull(eventId);

        return repository.findByIdForUpdate(eventId)
                .filter(message -> message.getStatus() == OutboxStatus.FAILED)
                .map(message -> {
                    int previousAttempts = message.getAttempts();
                    String previousError = message.getLastError();

                    message.replay(clock.instant());

                    OutboxMessageEntity saved = repository.saveAndFlush(message);

                    return new ReplayedOutboxMessage(
                            saved.getEventId(),
                            saved.getEventType(),
                            saved.getAggregateType(),
                            saved.getAggregateId(),
                            saved.getAggregateVersion(),
                            saved.getRoutingKey(),
                            saved.getCorrelationId(),
                            previousAttempts,
                            previousError,
                            saved.getPersistenceVersion());
                });
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, isolation = Isolation.READ_COMMITTED)
    public Optional<FailedOutboxMessage> lockFailed(UUID eventId) {

        Objects.requireNonNull(eventId);

        return repository.findByIdForUpdate(eventId)
                .filter(message -> message.getStatus() == OutboxStatus.FAILED)
                .map(OutboxPublicationRepositoryAdapter::toFailed);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true)
    public List<FailedOutboxMessage> findFailed(int limit) {

        requirePositive(limit, "Limit");

        return repository.findFailed(limit)
                .stream()
                .map(OutboxPublicationRepositoryAdapter::toFailed)
                .toList();
    }

    private static FailedOutboxMessage toFailed(OutboxMessageEntity message) {
        return new FailedOutboxMessage(
                message.getEventId(),
                message.getEventType(),
                message.getSchemaVersion(),
                message.getAggregateType(),
                message.getAggregateId(),
                message.getAggregateVersion(),
                message.getEventSequence(),
                message.getRoutingKey(),
                message.getOccurredAt(),
                message.getCorrelationId(),
                message.getAttempts(),
                message.getLastError());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true)
    public OutboxStatistics statistics() {

        long pending = 0;
        long processing = 0;
        long published = 0;
        long failed = 0;

        for (Object[] row : repository.countByStatus()) {
            long count = ((Number) row[1]).longValue();

            switch (OutboxStatus.valueOf((String) row[0])) {
                case PENDING -> pending = count;
                case PROCESSING -> processing = count;
                case PUBLISHED -> published = count;
                case FAILED -> failed = count;
            }
        }

        return new OutboxStatistics(
                pending,
                processing,
                published,
                failed,
                repository.findOldestOccurredAt(
                        EnumSet.of(OutboxStatus.PENDING, OutboxStatus.PROCESSING)));
    }

    private boolean updateClaimedMessage(
            UUID eventId,
            UUID claimToken,
            BiConsumer<OutboxMessageEntity, Instant> operation) {

        Objects.requireNonNull(eventId);
        Objects.requireNonNull(claimToken);

        return repository.findByIdForUpdate(eventId)
                .map(message -> {
                    // Read after the lock: a lease that expired while this
                    // transaction waited must not be honoured.
                    Instant now = clock.instant();

                    if (!message.isClaimOwnedBy(claimToken, now)) {
                        return false;
                    }

                    operation.accept(message, now);

                    return true;
                })
                .orElse(false);
    }

    private static void requirePositive(int value, String name) {
        if (value < 1) {
            throw new IllegalArgumentException(name + " must be positive");
        }
    }
}
