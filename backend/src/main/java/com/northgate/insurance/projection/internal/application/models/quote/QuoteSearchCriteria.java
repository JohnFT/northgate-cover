package com.northgate.insurance.projection.internal.application.models.quote;

/**
 * Optional filters; {@code null} means "any". The status filter is evaluated
 * at the query instant (EXPIRED is derived).
 */
public record QuoteSearchCriteria(
        QuoteStatus status,
        QuoteReviewStatus reviewStatus,
        String businessType,
        String businessNamePrefix,
        boolean readyToIssue) {

    public QuoteSearchCriteria(QuoteStatus status, QuoteReviewStatus reviewStatus,
            String businessType, String businessNamePrefix) {
        this(status, reviewStatus, businessType, businessNamePrefix, false);
    }

    public static QuoteSearchCriteria any() {
        return new QuoteSearchCriteria(null, null, null, null);
    }

    public QuoteSearchCriteria {
        businessType = blankToNull(businessType);
        businessNamePrefix = blankToNull(businessNamePrefix);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
