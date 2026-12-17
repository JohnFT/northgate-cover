package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;
import java.util.UUID;

/** Envelope metadata of an outbox message; the payload is never exposed. */
public record OutboxMessageSummary(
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
        String lastError,
        boolean replayable) {
}
