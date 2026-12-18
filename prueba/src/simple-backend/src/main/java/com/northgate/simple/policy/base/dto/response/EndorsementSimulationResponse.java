package com.northgate.simple.policy.base.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Endorsement preview: the premium now and after the change, and the prorated impact. */
public record EndorsementSimulationResponse(UUID policyId, BigDecimal currentInsuredValue, BigDecimal newInsuredValue,
        BigDecimal currentAnnualPremium, BigDecimal newAnnualPremium, LocalDate effectiveDate, LocalDate termStart,
        LocalDate termEnd, long termDays, long remainingDays, BigDecimal financialImpact, String currency,
        String businessType, BigDecimal ratePerMille, BigDecimal minimumPremium, BigDecimal riskLoadingThreshold,
        BigDecimal riskLoadingFactor, Breakdown currentBreakdown, Breakdown newBreakdown,
        BigDecimal annualPremiumDifference) {

    public record Breakdown(BigDecimal insuredValue, BigDecimal basePremium, BigDecimal riskLoading,
            boolean riskLoadingApplied, BigDecimal minimumPremiumAdjustment, BigDecimal annualPremium) {
    }
}
