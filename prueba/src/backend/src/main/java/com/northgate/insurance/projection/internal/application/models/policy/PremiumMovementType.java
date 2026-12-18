package com.northgate.insurance.projection.internal.application.models.policy;

/** Ledger movement types as published in premium movement events. */
public enum PremiumMovementType {
    ISSUE,
    ENDORSEMENT,
    CANCELLATION,
    CANCELLATION_REVERSAL,
    ADJUSTMENT
}
