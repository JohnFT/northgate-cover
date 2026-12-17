package com.northgate.insurance.quotation.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.QuoteStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record QuoteIssued(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        UUID policyId,
        UserId issuedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "QuoteIssued";
    }

    public QuoteStatus status() {
        return QuoteStatus.ISSUED;
    }

}
