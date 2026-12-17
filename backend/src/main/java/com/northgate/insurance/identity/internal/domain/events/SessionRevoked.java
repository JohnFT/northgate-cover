package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record SessionRevoked(

        UUID eventId,

        UUID aggregateId,

        long aggregateVersion,

        Instant occurredAt,

        UserId userId,

        UserId performedBy,

        SessionRevocationReason reason

) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "SessionRevoked";
    }
}