package com.northgate.insurance.quotation.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public record QuoteRejected(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        String rejectedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "QuoteCreated";
    }

    public ReviewStatus reviewStatus() {
        return ReviewStatus.REJECTED;
    }

}
