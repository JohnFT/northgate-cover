package com.northgate.insurance.quotation.internal.domain.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.quotation.internal.domain.enums.ReviewStatus;
import com.northgate.insurance.quotation.internal.domain.valueobject.BusinessInformation;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record QuoteCreated(UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        BusinessInformation businessInformation,
        InsuredValue insuredValue,
        Money annualPremium,
        LocalDate startDate,
        Instant expiredAt,
        ReviewStatus reviewStatus,
        String marketId,
        int marketVersion,
        UserId createdBy,
        String reason

) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "QuoteCreated";
    }

}
