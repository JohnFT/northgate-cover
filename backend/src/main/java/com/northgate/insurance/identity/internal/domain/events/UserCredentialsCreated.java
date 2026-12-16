package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record UserCredentialsCreated(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        Set<Role> roles,
        UserId performedBy,
        String reason) implements DomainEventInterface {

    public UserCredentialsCreated {
        roles = Set.copyOf(roles);
    }

    @Override
    public String eventType() {
        return "AgentCredentialsCreated";
    }
}