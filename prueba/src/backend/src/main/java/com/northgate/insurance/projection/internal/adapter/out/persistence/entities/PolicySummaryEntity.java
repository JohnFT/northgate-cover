package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Row of {@code read_model.policy_summary} (JDBC-mapped, adapter only). */
public record PolicySummaryEntity(
        UUID policyId,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        LocalDate startDate,
        LocalDate endDate,
        String currency,
        long latestVersionNumber,
        BigDecimal netPremium,
        LocalDate cancellationEffectiveDate,
        Instant issuedAt,
        long aggregateVersion,
        UUID lastEventId,
        Instant projectedAt) {
}
