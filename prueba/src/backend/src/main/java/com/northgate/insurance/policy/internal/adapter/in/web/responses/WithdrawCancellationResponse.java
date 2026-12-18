package com.northgate.insurance.policy.internal.adapter.in.web.responses;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record WithdrawCancellationResponse(
        UUID policyId,

        UUID cancellationId,

        long aggregateVersion,

        LocalDate cancellationEffectiveDate,

        String status,

        BigDecimal reversalAmount,

        BigDecimal financialImpact,

        String currency

) {
}