package com.northgate.simple.rating.base.dto.response;

import java.math.BigDecimal;
import java.util.Map;

public record MarketResponse(String currency, String marketId, int marketVersion, BigDecimal minimumInsuredValue,
        BigDecimal maximumInsuredValue, BigDecimal minimumPremium, BigDecimal riskLoadingThreshold,
        BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold, Map<String, BigDecimal> rates,
        int startDateWindowDays, int coverageMonths) {
}
