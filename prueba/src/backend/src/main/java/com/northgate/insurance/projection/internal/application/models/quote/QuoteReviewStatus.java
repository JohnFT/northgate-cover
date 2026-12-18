package com.northgate.insurance.projection.internal.application.models.quote;

public enum QuoteReviewStatus {
    NOT_REQUIRED,
    PENDING,
    APPROVED,
    REJECTED;

    /** APPROVED and REJECTED are review decisions. */
    public boolean isDecision() {
        return this == APPROVED || this == REJECTED;
    }

    /** Whether the quote was routed to manual review at creation. */
    public boolean requiredManualReview() {
        return this != NOT_REQUIRED;
    }
}
