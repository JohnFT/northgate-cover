package com.northgate.insurance.agent.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.agent.api.models.AgentId;
import com.northgate.insurance.agent.internal.domain.enums.AgentStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record AgentActivated(UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        AgentId performedBy,
        String reason

) implements DomainEventInterface {
    @Override
    public String eventType() {
        return "AgentActivated";
    }

    public AgentStatus previousStatus() {
        return AgentStatus.INACTIVE;
    }

    public AgentStatus status() {
        return AgentStatus.ACTIVE;
    }
}
