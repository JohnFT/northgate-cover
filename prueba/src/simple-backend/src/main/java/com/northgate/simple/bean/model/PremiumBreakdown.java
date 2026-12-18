package com.northgate.simple.bean.model;

import java.math.BigDecimal;

/** Output of the rating rules: how the annual premium was obtained. */
public record PremiumBreakdown(
        BigDecimal insuredValue,
        BigDecimal ratePerMille,
        BigDecimal basePremium,
        BigDecimal riskLoading,
        boolean riskLoadingApplied,
        BigDecimal minimumPremiumAdjustment,
        BigDecimal annualPremium,
        boolean manualReviewRequired) {
}
