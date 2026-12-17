package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;
import java.util.UUID;

/**
 * A replayed message: back to PENDING with a fresh attempt budget, same event
 * id and content.
 */
public record OutboxReplayResult(
        UUID eventId,
        String eventType,
        String routingKey,
        int previousAttempts,
        String previousError,
        UUID auditEventId,
        Instant replayedAt) {
}
