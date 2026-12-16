package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record AuthenticationFailed(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        int failedAttempts) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "AuthenticationFailed";
    }
}