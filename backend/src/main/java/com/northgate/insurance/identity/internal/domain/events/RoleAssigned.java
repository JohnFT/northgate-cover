package com.northgate.insurance.identity.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record RoleAssigned(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        Role role,
        UserId performedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "RoleAssigned";
    }
}