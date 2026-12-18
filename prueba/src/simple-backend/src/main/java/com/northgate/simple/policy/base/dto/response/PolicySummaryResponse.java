package com.northgate.simple.policy.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.shared.dto.MoneyResponse;

/** PolicySummary of the main backend, evaluated on {@code asOf}. */
public record PolicySummaryResponse(
        UUID policyId,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        LocalDate coverageStartDate,
        LocalDate coverageEndDate,
        String currency,
        String status,
        LocalDate scheduledCancellationDate,
        long latestVersionNumber,
        Long currentVersionNumber,
        MoneyResponse currentInsuredValue,
        MoneyResponse currentAnnualPremium,
        MoneyResponse netPremium,
        Instant issuedAt,
        long projectedAggregateVersion,
        Instant projectedAt,
        LocalDate asOf) {
}
