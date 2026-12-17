package com.northgate.insurance.platform.internal.application.models.messaging;

import java.time.Instant;
import java.util.UUID;

/** Envelope metadata of a FAILED outbox message. The payload is never exposed. */
public record FailedOutboxMessage(
        UUID eventId,
        String eventType,
        int schemaVersion,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        int eventSequence,
        String routingKey,
        Instant occurredAt,
        UUID correlationId,
        int attempts,
        String lastError) {
}
