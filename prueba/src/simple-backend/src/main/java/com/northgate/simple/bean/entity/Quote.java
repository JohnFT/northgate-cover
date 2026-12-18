package com.northgate.simple.bean.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Quote(
        UUID id,
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        BigDecimal insuredValue,
        BigDecimal annualPremium,
        String currency,
        String marketId,
        int marketVersion,
        LocalDate startDate,
        String status,
        String reviewStatus,
        Instant reviewedAt,
        UUID reviewedBy,
        String reviewReason,
        String reason,
        Instant createdAt,
        UUID createdBy,
        Instant expiresAt,
        UUID policyId,
        String origin) {
}
