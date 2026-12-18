package com.northgate.simple.defaults.models;

import java.math.BigDecimal;
import java.util.Map;

/** Rating configuration of one market version (read from application.yml). */
public record Market(
        String id,
        int version,
        String currency,
        BigDecimal minimumInsuredValue,
        BigDecimal maximumInsuredValue,
        BigDecimal minimumPremium,
        BigDecimal riskLoadingThreshold,
        BigDecimal riskLoadingFactor,
        BigDecimal manualReviewThreshold,
        Map<String, BigDecimal> rates) {

    public BigDecimal rateFor(Enums.BusinessType type) {
        return rates.get(type.name());
    }
}
