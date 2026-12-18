package com.northgate.simple.defaults.beans.event;

import java.time.Instant;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

/** Integration event envelope, schema 2, identical to the main backend's. */
public record EventEnvelope(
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

    public static final int SCHEMA_VERSION = 2;
}
