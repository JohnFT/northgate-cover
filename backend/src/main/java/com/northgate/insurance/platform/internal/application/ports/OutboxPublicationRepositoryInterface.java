package com.northgate.insurance.platform.internal.application.ports;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.platform.internal.application.models.messaging.ClaimedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.FailedOutboxMessage;
import com.northgate.insurance.platform.internal.application.models.messaging.OutboxStatistics;
import com.northgate.insurance.platform.internal.application.models.messaging.ReplayedOutboxMessage;

/**
 * Publication state of outbox messages. Every method runs in its own short
 * READ_COMMITTED transaction ({@code REQUIRES_NEW}) and reads the current time
 * from the injected clock after acquiring its row locks, so a decision is
 * never based on a timestamp taken before a lock wait.
 *
 * <p>
 * State-changing methods that take a claim token are fenced: they lock the
 * row and apply the change only if it is still PROCESSING under that token
 * and the lease has not expired. They return {@code false} otherwise
 * (ownership lost), which is an expected concurrency outcome.
 */
public interface OutboxPublicationRepositoryInterface {

    /**
     * Claims the oldest available message (PENDING and due by
     * {@code dueBy}, or PROCESSING with an expired lease) that has attempts
     * left, using {@code FOR UPDATE SKIP LOCKED}. Increments its attempt
     * counter.
     *
     * @param dueBy the start of the publication cycle. A message retried
     *              during the cycle is due after it, so one cycle attempts a
     *              message at most once even when its backoff is shorter than
     *              the cycle.
     */
    Optional<ClaimedOutboxMessage> claimNext(
            Duration leaseDuration,
            int maxAttempts,
            Instant dueBy);

    boolean markAsPublished(
            UUID eventId,
            UUID claimToken);

    boolean scheduleRetry(
            UUID eventId,
            UUID claimToken,
            Duration retryDelay,
            String error);

    boolean markAsFailed(
            UUID eventId,
            UUID claimToken,
            String error);

    /**
     * Marks as FAILED the messages that can no longer be claimed because they
     * used every attempt: PENDING ones and PROCESSING ones whose lease
     * expired (the publisher crashed during the last attempt).
     *
     * @return number of messages marked as failed
     */
    int failExhaustedMessages(
            int maxAttempts,
            int batchSize);

    /**
     * Resets a FAILED message to PENDING with a fresh attempt budget, under a
     * row lock. The event content is never modified. Unlike the other
     * methods it requires the caller's transaction, so that the caller can
     * append the replay audit record atomically.
     *
     * @return empty if the message does not exist or is not FAILED
     */
    Optional<ReplayedOutboxMessage> replayFailed(UUID eventId);

    /**
     * Locks a FAILED message ({@code SELECT ... FOR UPDATE}) in the caller's
     * transaction so that its replay eligibility can be checked before
     * {@link #replayFailed(UUID)} changes it.
     *
     * @return empty if the message does not exist or is not FAILED
     */
    Optional<FailedOutboxMessage> lockFailed(UUID eventId);

    /** FAILED messages, oldest first. */
    List<FailedOutboxMessage> findFailed(int limit);

    OutboxStatistics statistics();
}
