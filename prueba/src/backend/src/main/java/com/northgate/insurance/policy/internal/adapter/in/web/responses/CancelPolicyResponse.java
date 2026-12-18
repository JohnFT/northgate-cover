package com.northgate.insurance.policy.internal.adapter.in.web.responses;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CancelPolicyResponse(

        UUID policyId,

        UUID cancellationId,

        long aggregateVersion,

        String status,

        BigDecimal refund,

        BigDecimal financialImpact,

        String currency,

        LocalDate effectiveDate

) {
}