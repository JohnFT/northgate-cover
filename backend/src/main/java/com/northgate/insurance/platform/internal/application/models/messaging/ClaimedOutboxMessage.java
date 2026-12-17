package com.northgate.insurance.platform.internal.application.models.messaging;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

public record ClaimedOutboxMessage(
        IntegrationEvent event,
        UUID claimToken,
        int attempts,
        Instant lockedUntil) {

    public ClaimedOutboxMessage {
        Objects.requireNonNull(event);
        Objects.requireNonNull(claimToken);
        Objects.requireNonNull(lockedUntil);

        if (attempts < 1) {
            throw new IllegalArgumentException(
                    "Attempts must be greater than zero");
        }
    }

    public UUID eventId() {
        return event.eventId();
    }

    public boolean hasExpiredLease(Instant now) {
        Objects.requireNonNull(now);

        return !lockedUntil.isAfter(now);
    }
}