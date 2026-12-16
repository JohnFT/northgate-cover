package com.northgate.insurance.user.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.enums.UserStatus;

public record UserCreated(UUID eventId, UUID aggregateId, long aggregateVersion, Instant occurredAt,
        String username,
        String firstName,
        String lastName,
        UserId preformerdBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentCreated";
    }

    public UserStatus status() {
        return UserStatus.ACTIVE;
    }
}
