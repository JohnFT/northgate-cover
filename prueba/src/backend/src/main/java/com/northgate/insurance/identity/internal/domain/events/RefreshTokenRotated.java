package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record RefreshTokenRotated(

        UUID eventId,

        UUID aggregateId,

        long aggregateVersion,

        Instant occurredAt,

        UserId userId,

        Instant previousRefreshTokenExpiresAt,

        Instant refreshTokenExpiresAt,

        Instant sessionExpiresAt

) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "RefreshTokenRotated";
    }
}