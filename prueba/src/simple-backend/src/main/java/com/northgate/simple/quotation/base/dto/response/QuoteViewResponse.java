package com.northgate.simple.quotation.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.shared.dto.MoneyResponse;

/** QuoteView of the main backend. "projected" = last change here, there is no separate read model. */
public record QuoteViewResponse(
        UUID quoteId,
        String status,
        String reviewStatus,
        boolean manualReviewRequired,
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        MoneyResponse insuredValue,
        MoneyResponse annualPremium,
        String marketId,
        int marketVersion,
        LocalDate startDate,
        Instant evaluatedAt,
        Instant createdAt,
        UUID createdBy,
        String createdByName,
        Instant expiresAt,
        Instant reviewedAt,
        UUID reviewedBy,
        String reviewedByName,
        String reviewReason,
        UUID policyId,
        Instant issuedAt,
        long projectedAggregateVersion,
        Instant projectedAt) {
}
