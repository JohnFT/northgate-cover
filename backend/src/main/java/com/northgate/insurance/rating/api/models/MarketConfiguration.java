package com.northgate.insurance.rating.api.models;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;

public record MarketConfiguration(MarketConfigurationId id, int version, Currency currency,
        BigDecimal minimumInsuredValue,
        BigDecimal maximumInsuredValue, BigDecimal minimumPremium,
        BigDecimal riskLoadingThreshold,
        BigDecimal riskLoadingFactor,
        BigDecimal manualReviewThreshold,
        Map<BusinessType, BigDecimal> rates) {

    public MarketConfiguration {
        rates = Map.copyOf(rates);
    }

    public BigDecimal rateFor(BusinessType businessType) {
        BigDecimal rate = rates.get(businessType);
        if (rate == null) {
            throw new IllegalArgumentException("Rane not configured for " + businessType);
        }
        return rate;
    }

}
