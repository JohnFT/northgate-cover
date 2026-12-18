package com.northgate.insurance.platform.internal.application.models.messaging;

import java.time.Instant;

/**
 * Point-in-time outbox counts for monitoring.
 *
 * @param oldestUnpublishedOccurredAt occurrence time of the oldest PENDING or
 *                                    PROCESSING message, or null if none
 */
public record OutboxStatistics(
        long pending,
        long processing,
        long published,
        long failed,
        Instant oldestUnpublishedOccurredAt) {

    public static OutboxStatistics empty() {
        return new OutboxStatistics(0, 0, 0, 0, null);
    }
}
