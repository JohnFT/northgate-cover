package com.northgate.simple.defaults.beans.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record QuoteResponse(
        UUID id,
        String businessName,
        String businessIdType,
        String businessIdNumber,
        String businessType,
        MoneyResponse insuredValue,
        MoneyResponse annualPremium,
        LocalDate startDate,
        String status,
        String reviewStatus,
        boolean manualReviewRequired,
        String reason,
        Instant createdAt,
        String createdByName,
        Instant expiresAt,
        Instant reviewedAt,
        String reviewedByName,
        String reviewReason,
        String marketId,
        int marketVersion,
        UUID policyId,
        String origin) {
}
