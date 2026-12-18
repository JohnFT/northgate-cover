package com.northgate.insurance.platform.internal.application.services.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import com.northgate.insurance.platform.internal.application.models.messaging.ClaimedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationResult;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventPublisherInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

/**
 * Publishes outbox messages to the broker, one claimed message at a time
 * (ADR 0004, "Outbox publication").
 *
 * <p>
 * One cycle:
 * <ol>
 * <li>Mark messages that used every attempt as FAILED.</li>
 * <li>Claim one message (own short transaction, committed).</li>
 * <li>Publish it with no transaction open and wait for the broker
 * outcome.</li>
 * <li>Persist the outcome in another short transaction, fenced by the claim
 * token.</li>
 * <li>Repeat until no message is available or {@code batchSize} messages were
 * handled.</li>
 * </ol>
 *
 * <p>
 * Each message gets its own lease starting when it is claimed, so a slow
 * broker confirmation for one message never eats into the lease of the next.
 * Delivery is at least once: if the broker accepted a message but the
 * PUBLISHED update fails or the lease was lost, the message is published
 * again later and consumers deduplicate by event id.
 *
 * <p>
 * This class is not transactional and must not be called inside a
 * transaction.
 */
public class OutboxPublisherService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxPublicationRepositoryInterface repository;

    private final Clock clock;

    private final IntegrationEventPublisherInterface publisher;

    private final RetryBackoffPolicy backoffPolicy;

    private final OutboxMetricsInterface metrics;

    private final int batchSize;

    private final int maxAttempts;

    private final Duration leaseDuration;

    public OutboxPublisherService(
            OutboxPublicationRepositoryInterface repository,
            IntegrationEventPublisherInterface publisher,
            RetryBackoffPolicy backoffPolicy,
            OutboxMetricsInterface metrics,
            int batchSize,
            int maxAttempts,
            Duration leaseDuration,
            Clock clock) {

        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
        this.publisher = Objects.requireNonNull(publisher);
        this.backoffPolicy = Objects.requireNonNull(backoffPolicy);
        this.metrics = Objects.requireNonNull(metrics);
        this.leaseDuration = Objects.requireNonNull(leaseDuration);

        if (batchSize < 1 || maxAttempts < 1) {
            throw new IllegalArgumentException("Batch size and maximum attempts must be positive");
        }

        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
    }

    /**
     * Runs one publication cycle.
     *
     * @return number of messages claimed in this cycle
     */
    public int publishPending() {
        return publishPending(() -> true);
    }

    /**
     * @param keepRunning checked before each claim; false stops the cycle
     *                    (graceful shutdown)
     */
    public int publishPending(BooleanSupplier keepRunning) {

        Objects.requireNonNull(keepRunning);

        int recovered = repository.failExhaustedMessages(maxAttempts, batchSize);

        if (recovered > 0) {
            metrics.recordExhaustedRecovered(recovered);
            LOGGER.warn("Marked {} outbox messages as FAILED after exhausting {} publication attempts",
                    recovered, maxAttempts);
        }

        // Only messages due when the cycle starts: a message whose retry is
        // scheduled during this cycle waits for the next one, so a cycle never
        // burns several attempts of the same message.
        Instant cycleStart = clock.instant();

        int handled = 0;

        while (handled < batchSize) {

            if (Thread.currentThread().isInterrupted() || !keepRunning.getAsBoolean()) {
                LOGGER.info("Outbox publication stopping; no further messages are claimed");
                break;
            }

            Optional<ClaimedOutboxMessage> claimed = repository.claimNext(leaseDuration, maxAttempts, cycleStart);

            if (claimed.isEmpty()) {
                break;
            }

            handled++;

            if (!publishClaimed(claimed.get())) {
                break;
            }
        }

        return handled;
    }

    /** @return false when the cycle must stop (interruption) */
    private boolean publishClaimed(ClaimedOutboxMessage message) {

        IntegrationEvent event = message.event();

        try (var eventIdScope = MDC.putCloseable("eventId", event.eventId().toString());
                var correlationScope = MDC.putCloseable("correlationId", event.correlationId().toString())) {

            long started = System.nanoTime();

            PublicationResult result = publishSafely(event);

            metrics.recordPublication(result.status(), Duration.ofNanos(System.nanoTime() - started));

            return switch (result.status()) {

                case CONFIRMED -> {
                    if (!repository.markAsPublished(event.eventId(), message.claimToken())) {
                        ownershipLost(message, "published");
                    } else {
                        LOGGER.debug("Published {} ({}) attempt {}",
                                event.eventType(), event.routingKey(), message.attempts());
                    }
                    yield true;
                }

                case SERIALIZATION_ERROR -> {
                    LOGGER.error("Outbox message {} ({}) cannot be serialized and is marked FAILED: {}",
                            event.eventId(), event.eventType(), result.detail());
                    fail(message, result, "serialization");
                    yield true;
                }

                case INTERRUPTED -> {
                    // Keep the interrupt flag; the lease expires and another
                    // cycle (or instance) reclaims the message.
                    Thread.currentThread().interrupt();
                    LOGGER.warn("Publication of {} interrupted; the claim lease will expire and the "
                            + "message will be reclaimed", event.eventId());
                    yield false;
                }

                default -> {
                    handleRetryable(message, result);
                    yield true;
                }
            };
        }
    }

    private void handleRetryable(ClaimedOutboxMessage message, PublicationResult result) {

        IntegrationEvent event = message.event();

        if (message.attempts() >= maxAttempts) {
            LOGGER.error("Outbox message {} ({}) failed attempt {}/{} and is marked FAILED: {}",
                    event.eventId(), event.routingKey(), message.attempts(), maxAttempts,
                    result.errorDescription());
            fail(message, result, "attempts_exhausted");
            return;
        }

        Duration delay = backoffPolicy.delayAfter(message.attempts());

        if (repository.scheduleRetry(event.eventId(), message.claimToken(), delay, result.errorDescription())) {
            metrics.recordRetryScheduled();
            LOGGER.warn("Outbox message {} ({}) attempt {}/{} failed with {}; retry in {} ms",
                    event.eventId(), event.routingKey(), message.attempts(), maxAttempts,
                    result.status(), delay.toMillis());
        } else {
            ownershipLost(message, "retry");
        }
    }

    private void fail(ClaimedOutboxMessage message, PublicationResult result, String reason) {

        if (repository.markAsFailed(message.eventId(), message.claimToken(), result.errorDescription())) {
            metrics.recordFailed(reason);
        } else {
            ownershipLost(message, "failed");
        }
    }

    private void ownershipLost(ClaimedOutboxMessage message, String transition) {
        metrics.recordOwnershipLost(transition);
        LOGGER.warn("Lost the claim of outbox message {} before recording '{}' (lease expired or "
                + "reclaimed); it may be published again", message.eventId(), transition);
    }

    private PublicationResult publishSafely(IntegrationEvent event) {
        try {
            return Objects.requireNonNull(publisher.publish(event), "Publisher returned no result");
        } catch (RuntimeException exception) {
            return PublicationResult.failure(
                    PublicationStatus.TRANSPORT_ERROR,
                    "Unexpected publisher failure: " + exception.getClass().getSimpleName());
        }
    }
}
