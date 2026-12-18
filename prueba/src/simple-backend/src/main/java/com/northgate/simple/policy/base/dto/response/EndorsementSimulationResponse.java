package com.northgate.simple.policy.base.dto.response;

import com.northgate.simple.rating.common.model.PremiumBreakdown;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record EndorsementSimulationResponse(UUID policyId, String currency, LocalDate effectiveDate,
        LocalDate termStart, LocalDate termEnd, long termDays, long remainingDays, PremiumBreakdown current,
        PremiumBreakdown proposed, BigDecimal annualPremiumDifference, BigDecimal financialImpact) {
}
