package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

import com.northgate.insurance.shared.Money;

/**
 * Policy as returned to readers, evaluated for the business date
 * {@code asOf}.
 *
 * <p>
 * The {@code current*} fields describe the version in force on
 * {@code asOf} and are null when the policy has no coverage on that date
 * (PENDING, CANCELLED, EXPIRED), exactly like
 * {@code Policy.getCurrentVersion(today)}. {@code latestVersionNumber} is the
 * most recently created version, which may not be in force yet.
 */
public record PolicySummaryView(
        UUID policyId,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        LocalDate startDate,
        LocalDate endDate,
        Currency currency,
        PolicyStatus status,
        LocalDate cancellationEffectiveDate,
        long latestVersionNumber,
        Long currentVersionNumber,
        Money currentInsuredValue,
        Money currentAnnualPremium,
        Money netPremium,
        Instant issuedAt,
        long aggregateVersion,
        Instant projectedAt,
        LocalDate asOf) {
}
