package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

/**
 * The user signed in with their temporary password, which became their
 * password; they must change it before doing anything else.
 */
public record TemporaryPasswordActivated(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "TemporaryPasswordActivated";
    }
}
