package com.northgate.simple.policy.base.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CancellationSimulationResponse(UUID policyId, BigDecimal annualPremium, LocalDate effectiveDate,
        LocalDate termStart, LocalDate termEnd, long termDays, long remainingDays, BigDecimal refund,
        String currency) {
}
