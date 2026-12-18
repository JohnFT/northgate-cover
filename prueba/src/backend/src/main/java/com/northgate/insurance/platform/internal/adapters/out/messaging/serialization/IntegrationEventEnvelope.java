package com.northgate.insurance.platform.internal.adapters.out.messaging.serialization;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.databind.JsonNode;

/**
 * Wire format of an integration event (ADR 0004). The payload is a nested
 * JSON object, never an escaped JSON string. {@code versionEventCount} is
 * omitted for schema-1 events.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IntegrationEventEnvelope(
        UUID eventId,
        String eventType,
        int schemaVersion,
        String aggregateType,
        UUID aggregateId,
        long aggregateVersion,
        int eventSequence,
        Integer versionEventCount,
        Instant occurredAt,
        UUID correlationId,
        UUID causationId,
        String routingKey,
        JsonNode payload) {
}