package com.northgate.insurance.policy.internal.domain.models;

public enum CancellationStatus {

    SCHEDULED,
    WITHDRAWN,
    EFFECTIVE;

    public boolean allowsWithdrawal() {
        return this == SCHEDULED;
    }

    public boolean isWithdrawn() {
        return this == WITHDRAWN;
    }

    public boolean isEffective() {
        return this == EFFECTIVE;
    }

    public boolean isTerminal() {
        return this == WITHDRAWN || this == EFFECTIVE;
    }
}
