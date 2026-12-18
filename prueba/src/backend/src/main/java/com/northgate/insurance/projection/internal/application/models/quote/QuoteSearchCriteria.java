package com.northgate.insurance.projection.internal.application.models.quote;

import java.util.Set;

/**
 * Optional filters; {@code null} means "any". The status filter is evaluated
 * at the query instant (EXPIRED is derived).
 */
public record QuoteSearchCriteria(
        QuoteStatus status,
        Set<QuoteReviewStatus> reviewStatuses,
        String businessType,
        String businessNamePrefix,
        String businessIdNumber,
        boolean readyToIssue) {

    public QuoteSearchCriteria(QuoteStatus status, QuoteReviewStatus reviewStatus,
            String businessType, String businessNamePrefix) {
        this(status, reviewStatus == null ? null : Set.of(reviewStatus), businessType, businessNamePrefix, null, false);
    }

    public static QuoteSearchCriteria any() {
        return new QuoteSearchCriteria(null, null, null, null);
    }

    public QuoteSearchCriteria {
        reviewStatuses = reviewStatuses == null ? Set.of() : Set.copyOf(reviewStatuses);
        businessIdNumber = blankToNull(businessIdNumber);
        businessType = blankToNull(businessType);
        businessNamePrefix = blankToNull(businessNamePrefix);
    }

    public boolean reviewHistory() {
        return !reviewStatuses.isEmpty()
                && Set.of(QuoteReviewStatus.APPROVED, QuoteReviewStatus.REJECTED).containsAll(reviewStatuses);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
