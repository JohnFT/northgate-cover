package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record AuthenticationStateReset(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        int previousFailedAttempts,
        Instant previousLockedUntil) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "AuthenticationStateReset";
    }
}