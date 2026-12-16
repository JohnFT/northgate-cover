package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record CredentialsUnlocked(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        int previousFailedAttempts,
        Instant previousLockedUntil,
        UserId performedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "CredentialsUnlocked";
    }
}