package com.northgate.insurance.projection.internal.application.models.quote;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.shared.Money;

/**
 * Stored facts of a quote in the read model ({@code quote_summary}).
 *
 * @param lifecycleStatus stored lifecycle: OPEN or ISSUED, never EXPIRED
 * @param reviewedAt      time of the approval or rejection, if any
 */
public record QuoteSummary(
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
        QuoteStatus lifecycleStatus,
        QuoteReviewStatus reviewStatus,
        Instant reviewedAt,
        UUID reviewedBy,
        String reviewReason,
        String marketId,
        int marketVersion,
        UUID policyId,
        Instant issuedAt,
        VersionStamp stamp) {

    public QuoteSummary {
        Objects.requireNonNull(quoteId, "Quote ID is required");
        Objects.requireNonNull(businessName, "Business name is required");
        Objects.requireNonNull(businessType, "Business type is required");
        Objects.requireNonNull(insuredValue, "Insured value is required");
        Objects.requireNonNull(annualPremium, "Annual premium is required");
        Objects.requireNonNull(startDate, "Start date is required");
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(expiresAt, "Expiration time is required");
        Objects.requireNonNull(lifecycleStatus, "Lifecycle status is required");
        Objects.requireNonNull(reviewStatus, "Review status is required");
        Objects.requireNonNull(marketId, "Market ID is required");
        Objects.requireNonNull(stamp, "Version stamp is required");

        if (!lifecycleStatus.isStorable()) {
            throw new IllegalArgumentException("EXPIRED is derived, never stored");
        }

        if (!insuredValue.currency().equals(annualPremium.currency())) {
            throw new IllegalArgumentException("Quote amounts must share one currency");
        }

        if (reviewStatus.isDecision() != (reviewedAt != null)) {
            throw new IllegalArgumentException("Review decision time is inconsistent");
        }

        if ((lifecycleStatus == QuoteStatus.ISSUED) != (policyId != null)
                || (policyId == null) != (issuedAt == null)) {
            throw new IllegalArgumentException("Issuance information is inconsistent");
        }
    }
}
