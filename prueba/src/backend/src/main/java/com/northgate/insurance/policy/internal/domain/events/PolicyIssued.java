package com.northgate.insurance.policy.internal.domain.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.policy.internal.domain.valuobjects.BusinessInformation;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public record PolicyIssued(
        UUID eventId,
        UUID aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        UUID quoteId,
        PolicyNumber policyNumber,
        BusinessInformation businessInformation,
        InsuredValue insuredValue,
        Money annualPremium,
        LocalDate startDate,
        LocalDate endDate,
        MarketConfigurationId marketConfigurationId,
        UserId issuedBy,
        String reason) implements DomainEventInterface {

    @Override
    public String eventType() {
        return "PolicyIssued";
    }

}
