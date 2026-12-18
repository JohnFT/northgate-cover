package com.northgate.insurance.projection.internal.adapter.in.web.responses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummaryView;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "QuoteView", description = "Projected quote (CQRS read model). Eventually consistent with the "
        + "command side: compare projectedAggregateVersion with the aggregateVersion returned by a command.")
public record QuoteViewResponse(
        @Schema(example = "3f1d8f9c-6a51-4f7e-9a0b-2c5e1d7a9b10") UUID quoteId,
        @Schema(example = "Trattoria Roma") String businessName,
        @Schema(nullable = true, allowableValues = { "NIT", "VAT", "EIN", "OTHER" }) String businessIdType,
        @Schema(nullable = true, maxLength = 20) String businessIdNumber,
        @Schema(example = "RESTAURANT", allowableValues = { "OFFICE", "RETAIL_SHOP", "RESTAURANT", "WORKSHOP" })
        String businessType,
        MoneyResponse insuredValue,
        @Schema(description = "Original quoted annual premium (preserved at issuance)") MoneyResponse annualPremium,
        @Schema(description = "Requested coverage start date", example = "2027-02-01") LocalDate startDate,
        Instant createdAt,
        @Schema(description = "User who created the quote; null for quotes projected before it was recorded",
                nullable = true) UUID createdBy,
        @Schema(description = "Creator full name; null when unknown", nullable = true) String createdByName,
        @Schema(description = "Quote validity end (exclusive instant)") Instant expiresAt,
        @Schema(description = "OPEN or ISSUED as stored; EXPIRED derived from expiresAt at query time",
                allowableValues = { "OPEN", "ISSUED", "EXPIRED" }) String status,
        @Schema(allowableValues = { "NOT_REQUIRED", "PENDING", "APPROVED", "REJECTED" }) String reviewStatus,
        @Schema(description = "Whether the quote was routed to manual review") boolean manualReviewRequired,
        @Schema(nullable = true) Instant reviewedAt,
        @Schema(description = "User who approved or rejected the quote", nullable = true) UUID reviewedBy,
        @Schema(description = "Reviewer full name; null when unknown", nullable = true, example = "Ana García")
        String reviewedByName,
        @Schema(description = "Reason given with the review decision", nullable = true) String reviewReason,
        @Schema(description = "Market configuration identifier", example = "EXERCISE_EUR") String marketId,
        @Schema(description = "Immutable market configuration version used for rating", example = "1")
        int marketVersion,
        @Schema(description = "Issued policy, if any", nullable = true) UUID policyId,
        @Schema(nullable = true) Instant issuedAt,
        @Schema(description = "Last aggregate version applied to this view", example = "2")
        long projectedAggregateVersion,
        Instant projectedAt,
        @Schema(description = "Instant at which date-derived status was evaluated") Instant evaluatedAt) {

    public static QuoteViewResponse of(QuoteSummaryView view) {
        return of(view, null, null);
    }

    public static QuoteViewResponse of(QuoteSummaryView view, String createdByName, String reviewedByName) {
        return new QuoteViewResponse(
                view.quoteId(),
                view.businessName(),
                view.businessIdType(), view.businessIdNumber(),
                view.businessType(),
                MoneyResponse.of(view.insuredValue()),
                MoneyResponse.of(view.annualPremium()),
                view.startDate(),
                view.createdAt(),
                view.createdBy(),
                createdByName,
                view.expiresAt(),
                view.status().name(),
                view.reviewStatus().name(),
                view.manualReviewRequired(),
                view.reviewedAt(),
                view.reviewedBy(),
                reviewedByName,
                view.reviewReason(),
                view.marketId(),
                view.marketVersion(),
                view.policyId(),
                view.issuedAt(),
                view.aggregateVersion(),
                view.projectedAt(),
                view.evaluatedAt());
    }
}
