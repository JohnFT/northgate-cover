package com.northgate.insurance.policy.internal.adapter.in.web.responses;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record EndorsePolicyResponse(

        UUID policyId,

        long aggregateVersion,

        long policyVersionNumber,

        BigDecimal annualPremium,

        BigDecimal financialImpact,

        String currency,

        LocalDate effectiveDate

) {
}