package com.northgate.simple.policy.base.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record WithdrawEndorsementResponse(UUID policyId, long versionNumber, long aggregateVersion,
        LocalDate endorsementEffectiveDate, String status, BigDecimal reversalAmount, BigDecimal financialImpact,
        String currency) {
}
