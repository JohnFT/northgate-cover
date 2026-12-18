package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Row of {@code read_model.quote_summary}. JDBC-mapped persistence entity
 * (not managed by JPA, see ADR 0003); never leaves the adapter.
 */
public record QuoteSummaryEntity(
        UUID quoteId,
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        BigDecimal insuredValue,
        BigDecimal annualPremium,
        String currency,
        LocalDate startDate,
        Instant createdAt,
        UUID createdBy,
        Instant expiresAt,
        String lifecycleStatus,
        String reviewStatus,
        Instant reviewedAt,
        UUID reviewedBy,
        String reviewReason,
        String marketId,
        int marketVersion,
        UUID policyId,
        Instant issuedAt,
        long aggregateVersion,
        UUID lastEventId,
        Instant projectedAt) {
}
