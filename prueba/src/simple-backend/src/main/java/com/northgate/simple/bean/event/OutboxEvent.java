package com.northgate.simple.bean.event;

import java.time.Instant;
import java.util.UUID;

/** A row of the outbox: the serialized envelope waiting to be published. */
public record OutboxEvent(UUID eventId, String routingKey, String body, Instant createdAt) {
}
