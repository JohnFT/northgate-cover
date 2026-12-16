package com.northgate.insurance.agent.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.agent.api.models.AgentId;
import com.northgate.insurance.agent.internal.domain.enums.AgentStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record AgentCreated(UUID eventId, UUID aggregateId, long aggregateVersion, Instant occurredAt,
        String username,
        String firstName,
        String lastName,
        AgentId preformerdBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentCreated";
    }

    public AgentStatus status() {
        return AgentStatus.ACTIVE;
    }
}
