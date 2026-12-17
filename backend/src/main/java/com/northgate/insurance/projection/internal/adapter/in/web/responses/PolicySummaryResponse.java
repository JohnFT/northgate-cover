package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.policy.PolicySummaryView;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "PolicySummary", description = "Projected policy evaluated for the business date asOf. current* "
        + "fields describe the version in force on asOf and are null when the policy has no coverage that day.")
public record PolicySummaryResponse(
        UUID policyId,
        @Schema(example = "POL-2027-000123") String policyNumber,
        UUID quoteId,
        @Schema(example = "Trattoria Roma") String businessName,
        @Schema(example = "RESTAURANT") String businessType,
        @Schema(description = "Coverage start (inclusive)", example = "2027-02-01") LocalDate coverageStartDate,
        @Schema(description = "Coverage end (inclusive): start + 12 months - 1 day", example = "2028-01-31")
        LocalDate coverageEndDate,
        @Schema(example = "EUR") String currency,
        @Schema(description = "Derived from the dates for asOf, never stored",
                allowableValues = { "PENDING", "ACTIVE", "CANCELLATION_SCHEDULED", "CANCELLED", "EXPIRED" })
        String status,
        @Schema(description = "Effective date of the outstanding cancellation", nullable = true) LocalDate scheduledCancellationDate,
        @Schema(description = "Most recently created policy version (may not be in force yet)", example = "2")
        long latestVersionNumber,
        @Schema(description = "Version in force on asOf", example = "1", nullable = true) Long currentVersionNumber,
        @Schema(nullable = true) MoneyResponse currentInsuredValue,
        @Schema(description = "Annual premium of the version in force", nullable = true) MoneyResponse currentAnnualPremium,
        @Schema(description = "Sum of all premium movements (charges minus refunds); not the annual premium")
        MoneyResponse netPremium,
        Instant issuedAt,
        @Schema(description = "Last policy aggregate version applied to this view", example = "3")
        long projectedAggregateVersion,
        Instant projectedAt,
        @Schema(description = "Business date used for the evaluation", example = "2027-03-15") LocalDate asOf) {

    public static PolicySummaryResponse of(PolicySummaryView view) {
        return new PolicySummaryResponse(
                view.policyId(),
                view.policyNumber(),
                view.quoteId(),
                view.businessName(),
                view.businessType(),
                view.startDate(),
                view.endDate(),
                view.currency().getCurrencyCode(),
                view.status().name(),
                view.cancellationEffectiveDate(),
                view.latestVersionNumber(),
                view.currentVersionNumber(),
                MoneyResponse.of(view.currentInsuredValue()),
                MoneyResponse.of(view.currentAnnualPremium()),
                MoneyResponse.of(view.netPremium()),
                view.issuedAt(),
                view.aggregateVersion(),
                view.projectedAt(),
                view.asOf());
    }
}
