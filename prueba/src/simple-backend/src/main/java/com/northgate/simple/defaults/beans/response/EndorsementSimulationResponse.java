package com.northgate.simple.defaults.beans.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.defaults.models.PremiumBreakdown;

public record EndorsementSimulationResponse(UUID policyId, String currency, LocalDate effectiveDate,
        LocalDate termStart, LocalDate termEnd, long termDays, long remainingDays, PremiumBreakdown current,
        PremiumBreakdown proposed, BigDecimal annualPremiumDifference, BigDecimal financialImpact) {
}
