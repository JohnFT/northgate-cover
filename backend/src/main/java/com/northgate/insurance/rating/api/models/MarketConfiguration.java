package com.northgate.insurance.rating.api.models;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Map;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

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

    /** Check the original decimal before Money rounds to the currency scale. */
    public void validateInsuredValue(BigDecimal amount) {
        if (amount.compareTo(minimumInsuredValue) < 0 || amount.compareTo(maximumInsuredValue) > 0) {
            throw new BusinessException(ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value is outside market limits",
                    Map.of("minimum", minimumInsuredValue, "maximum", maximumInsuredValue,
                            "currency", currency.getCurrencyCode()));
        }
    }

    public BigDecimal rateFor(BusinessType businessType) {
        BigDecimal rate = rates.get(businessType);
        if (rate == null) {
            throw new IllegalArgumentException("Rane not configured for " + businessType);
        }
        return rate;
    }

}
