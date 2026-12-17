package com.northgate.insurance.quotation.api.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.rating.api.models.BusinessType;
import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.rating.api.models.MarketConfigurationId;
import com.northgate.insurance.shared.Money;

public record QuoteInformation(UUID quoteId,
        String businessName,
        BusinessType businessType,
        InsuredValue insuredValue,
        Money annualPremium,
        LocalDate startDate,
        Instant createdAt,
        Instant expiredAt,
        MarketConfigurationId marketConfigurationId,
        long aggregateVersion) {

    public QuoteInformation {
        Objects.requireNonNull(quoteId);
        Objects.requireNonNull(businessName);
        Objects.requireNonNull(businessType);
        Objects.requireNonNull(insuredValue);
        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(startDate);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(expiredAt);
        Objects.requireNonNull(marketConfigurationId);

        if (businessName.isBlank()) {
            throw new IllegalArgumentException(
                    "Business name is required");
        }

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException(
                    "Aggregate version must be positive");
        }
    }
}
