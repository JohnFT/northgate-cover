package com.northgate.insurance.projection.internal.application.models.policy;

import java.util.UUID;

/**
 * Optional filters; {@code null} means "any". The status filter is evaluated
 * for the query's business date.
 */
public record PolicySearchCriteria(
        PolicyStatus status,
        String businessType,
        String businessNamePrefix,
        String policyNumber,
        UUID quoteId) {

    public static PolicySearchCriteria any() {
        return new PolicySearchCriteria(null, null, null, null, null);
    }

    public PolicySearchCriteria {
        businessType = blankToNull(businessType);
        businessNamePrefix = blankToNull(businessNamePrefix);
        policyNumber = blankToNull(policyNumber);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
