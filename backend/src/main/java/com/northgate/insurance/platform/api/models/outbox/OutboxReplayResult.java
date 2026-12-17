package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A replayed message: back to PENDING with a fresh attempt budget, same event
 * id and content.
 */
public record OutboxReplayResult(
        UUID eventId,
        String eventType,
        String routingKey,
        int previousAttempts,
        @Schema(nullable = true) String previousError,
        UUID auditEventId,
        Instant replayedAt) {
}
