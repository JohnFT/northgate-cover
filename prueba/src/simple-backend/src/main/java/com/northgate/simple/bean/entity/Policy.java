package com.northgate.simple.bean.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Policy(
        UUID id,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        String currency,
        String marketId,
        int marketVersion,
        LocalDate startDate,
        LocalDate endDate,
        Instant issuedAt,
        UUID issuedBy,
        String issueReason,
        String origin) {
}
