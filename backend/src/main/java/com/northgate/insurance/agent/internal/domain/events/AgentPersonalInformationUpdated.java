package com.northgate.insurance.agent.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.agent.api.models.AgentId;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record AgentPersonalInformationUpdated(UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        String previousFirstName,
        String previousLastName,
        String firstName,
        String lastName,
        AgentId performedBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentPersonalInformationUpdated";
    }

}
