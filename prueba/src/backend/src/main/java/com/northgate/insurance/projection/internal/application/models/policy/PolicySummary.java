package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.shared.Money;

/**
 * Stored facts of a policy listing row ({@code policy_summary}).
 *
 * @param latestVersionNumber       highest version created; not necessarily
 *                                  the version in force
 * @param netPremium                sum of all premium movements
 * @param cancellationEffectiveDate nullable: outstanding cancellation date
 */
public record PolicySummary(
        UUID policyId,
        String policyNumber,
        UUID quoteId,
        String businessName,
        String businessType,
        LocalDate startDate,
        LocalDate endDate,
        Currency currency,
        long latestVersionNumber,
        Money netPremium,
        LocalDate cancellationEffectiveDate,
        Instant issuedAt,
        VersionStamp stamp) {

    public PolicySummary {
        Objects.requireNonNull(policyId, "Policy ID is required");
        Objects.requireNonNull(policyNumber, "Policy number is required");
        Objects.requireNonNull(quoteId, "Quote ID is required");
        Objects.requireNonNull(businessName, "Business name is required");
        Objects.requireNonNull(businessType, "Business type is required");
        Objects.requireNonNull(startDate, "Start date is required");
        Objects.requireNonNull(endDate, "End date is required");
        Objects.requireNonNull(currency, "Currency is required");
        Objects.requireNonNull(netPremium, "Net premium is required");
        Objects.requireNonNull(issuedAt, "Issue time is required");
        Objects.requireNonNull(stamp, "Version stamp is required");

        if (latestVersionNumber < 1) {
            throw new IllegalArgumentException("Latest version number must be positive");
        }

        if (!netPremium.currency().equals(currency)) {
            throw new IllegalArgumentException("Net premium currency mismatch");
        }
    }
}
