package com.northgate.insurance.platform.api.models.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

/** Keyset position in the outbox event history. */
public record EventHistoryPosition(Instant occurredAt, UUID eventId) {

    public EventHistoryPosition {
        Objects.requireNonNull(occurredAt, "Occurrence time is required");
        Objects.requireNonNull(eventId, "Event ID is required");
    }

    public static EventHistoryPosition of(IntegrationEvent event) {
        return new EventHistoryPosition(event.occurredAt(), event.eventId());
    }
}
