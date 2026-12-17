package com.northgate.insurance.quotation.internal.domain.events;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record QuoteRejected(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        UserId rejectedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "QuoteRejected";
    }

    public ReviewStatus reviewStatus() {
        return ReviewStatus.REJECTED;
    }

}
