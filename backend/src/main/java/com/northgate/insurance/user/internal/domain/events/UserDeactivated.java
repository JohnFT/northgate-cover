package com.northgate.insurance.user.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.enums.UserStatus;

public record UserDeactivated(UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        UserId performedBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentDeactivated";
    }

    public UserStatus previousStatus() {
        return UserStatus.ACTIVE;
    }

    public UserStatus status() {
        return UserStatus.INACTIVE;
    }
}
