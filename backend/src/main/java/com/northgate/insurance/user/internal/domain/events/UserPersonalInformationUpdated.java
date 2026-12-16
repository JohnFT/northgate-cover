package com.northgate.insurance.user.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record UserPersonalInformationUpdated(UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        String previousFirstName,
        String previousLastName,
        String firstName,
        String lastName,
        UserId performedBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentPersonalInformationUpdated";
    }

}
