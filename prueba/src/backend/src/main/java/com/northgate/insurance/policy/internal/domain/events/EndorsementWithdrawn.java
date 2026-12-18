package com.northgate.insurance.policy.internal.domain.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;


import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record EndorsementWithdrawn(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        long versionNumber,
        LocalDate effectiveDate,
        UserId performedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "EndorsementWithdrawn";
    }
}