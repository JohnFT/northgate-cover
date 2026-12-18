package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.required;

import java.util.UUID;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;

/**
 * {@code quote.quote.approved} and {@code quote.quote.rejected}. The reviewer
 * and reason were added later: events published before carry neither, so
 * both are nullable.
 */
public record QuoteReviewedPayload(QuoteReviewStatus reviewStatus, UUID reviewedBy, String reviewReason) {

    public QuoteReviewedPayload {
        required(reviewStatus, "reviewStatus");

        if (!reviewStatus.isDecision()) {
            throw new IllegalArgumentException("A review must approve or reject");
        }
    }
}
