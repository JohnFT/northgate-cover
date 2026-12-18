package com.northgate.simple.policy.base.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** status is the policy's status today; refund is positive, financialImpact the signed movement. */
public record CancelPolicyResponse(UUID policyId, UUID cancellationId, long aggregateVersion, String status,
        BigDecimal refund, BigDecimal financialImpact, String currency, LocalDate effectiveDate) {
}
