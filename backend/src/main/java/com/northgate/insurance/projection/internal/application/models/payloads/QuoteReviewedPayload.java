package com.northgate.insurance.projection.internal.application.models.payloads;

import static com.northgate.insurance.projection.internal.application.models.payloads.PayloadValidation.required;

import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;

/** {@code quote.quote.approved} and {@code quote.quote.rejected}, schema version 1. */
public record QuoteReviewedPayload(QuoteReviewStatus reviewStatus) {

    public QuoteReviewedPayload {
        required(reviewStatus, "reviewStatus");

        if (!reviewStatus.isDecision()) {
            throw new IllegalArgumentException("A review must approve or reject");
        }
    }
}
