package com.northgate.insurance.projection.internal.application.models.policy;

/**
 * SCHEDULED and WITHDRAWN are stored; EFFECTIVE is a SCHEDULED cancellation
 * whose effective date has been reached, evaluated at query time.
 */
public enum PolicyCancellationStatus {
    SCHEDULED,
    WITHDRAWN,
    EFFECTIVE;

    public boolean isStorable() {
        return this != EFFECTIVE;
    }
}
