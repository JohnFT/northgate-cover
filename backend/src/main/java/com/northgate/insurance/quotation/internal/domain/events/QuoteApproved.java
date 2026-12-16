package com.northgate.insurance.quotation.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record QuoteApproved(UUID eventId, UUID aggregateId, long aggregateVersion, Instant occurredAt,
        String approvedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "QuoteApproved";
    }

    public ReviewStatus reviewStatus() {
        return ReviewStatus.APPROVED;
    }

}
