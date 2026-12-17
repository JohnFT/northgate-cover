package com.northgate.insurance.platform.internal.application.models.messaging;

import java.util.UUID;

/**
 * A FAILED message that was reset to PENDING.
 *
 * @param previousAttempts   attempts used before the replay
 * @param previousError      last error before the replay
 * @param persistenceVersion optimistic lock version after the replay
 */
public record ReplayedOutboxMessage(
        UUID eventId,
        String eventType,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        String routingKey,
        UUID correlationId,
        int previousAttempts,
        String previousError,
        long persistenceVersion) {
}
