package com.northgate.insurance.projection.internal.application.models.policy;

/**
 * Policy status evaluated for a business date. Never stored; see
 * {@code PolicyStatusEvaluator} for the precedence rules, which mirror
 * {@code Policy.getStatus(today)}.
 */
public enum PolicyStatus {
    PENDING,
    ACTIVE,
    CANCELLATION_SCHEDULED,
    CANCELLED,
    EXPIRED;

    public boolean hasCoverage() {
        return this == ACTIVE || this == CANCELLATION_SCHEDULED;
    }
}
