package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

/**
 * A temporary password was issued because the user said they forgot theirs.
 * Carries no performer (the request is anonymous) and never the password or
 * its hash.
 */
public record TemporaryPasswordIssued(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        Instant expiresAt) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "TemporaryPasswordIssued";
    }
}
