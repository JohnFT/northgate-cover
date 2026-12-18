package com.northgate.insurance.policy.internal.domain.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record PolicyEndorsed(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        long versionNumber,
        long previousVersionNumber,
        InsuredValue previousInsuredValue,
        InsuredValue newInsuredValue,
        Money previousAnnualPremium,
        Money newAnnualPremium,
        LocalDate effectiveDate,
        UserId performedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "PolicyEndorsed";
    }
}