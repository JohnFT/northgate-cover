package com.northgate.insurance.policy.internal.domain.models;

public enum PolicyStatus {
    PENDING,
    ACTIVE,
    CANCELLATION_SCHEDULED,
    CANCELLED,
    EXPIRED;

    public boolean allowsEndorsement() {
        return this == ACTIVE;
    }

    public boolean allowsCancellation() {
        return this == ACTIVE;
    }

    public boolean allowsCancellationWithdrawal() {
        return this == CANCELLATION_SCHEDULED;
    }

    public boolean isTerminal() {
        return this == CANCELLED || this == EXPIRED;
    }

    public boolean hasCoverage() {
        return this == ACTIVE
                || this == CANCELLATION_SCHEDULED;
    }
}
