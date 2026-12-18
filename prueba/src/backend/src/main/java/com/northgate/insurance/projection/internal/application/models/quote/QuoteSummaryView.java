package com.northgate.insurance.projection.internal.application.models.quote;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.shared.Money;

/**
 * Quote as returned to readers, with the lifecycle evaluated at
 * {@code evaluatedAt}.
 *
 * @param policyId nullable: the issued policy
 */
public record QuoteSummaryView(
        UUID quoteId,
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        Money insuredValue,
        Money annualPremium,
        LocalDate startDate,
        Instant createdAt,
        UUID createdBy,
        Instant expiresAt,
        QuoteStatus status,
        QuoteReviewStatus reviewStatus,
        boolean manualReviewRequired,
        Instant reviewedAt,
        UUID reviewedBy,
        String reviewReason,
        String marketId,
        int marketVersion,
        UUID policyId,
        Instant issuedAt,
        long aggregateVersion,
        Instant projectedAt,
        Instant evaluatedAt) {
}
