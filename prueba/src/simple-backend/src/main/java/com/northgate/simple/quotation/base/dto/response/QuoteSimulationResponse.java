package com.northgate.simple.quotation.base.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record QuoteSimulationResponse(String marketId, int marketVersion, String currency,
        BigDecimal minimumInsuredValue, BigDecimal maximumInsuredValue, BigDecimal minimumPremium,
        BigDecimal riskLoadingThreshold, BigDecimal riskLoadingFactor, BigDecimal manualReviewThreshold,
        int startDateWindowDays, int coverageMonths, List<Option> options) {

    public record Option(BigDecimal insuredValue, BigDecimal basePremium, BigDecimal riskLoading,
            BigDecimal minimumPremiumAdjustment, BigDecimal annualPremium, boolean riskLoadingApplied,
            boolean manualReviewRequired) {
    }
}
