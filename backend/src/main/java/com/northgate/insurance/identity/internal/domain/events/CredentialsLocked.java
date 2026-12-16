package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record CredentialsLocked(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        int failedAttempts,
        Instant lockedUntil) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "CredentialsLocked";
    }
}