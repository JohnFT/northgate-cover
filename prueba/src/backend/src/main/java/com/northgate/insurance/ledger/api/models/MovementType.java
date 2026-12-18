package com.northgate.insurance.ledger.api.models;

import java.util.Objects;

import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public enum MovementType {

    ISSUE,
    ENDORSEMENT,
    CANCELLATION,
    ENDORSEMENT_REVERSAL,
    CANCELLATION_REVERSAL,
    ADJUSTMENT;

    public boolean allowsAmount(Money amount) {

        Objects.requireNonNull(amount);

        return switch (this) {
            case ISSUE -> amount.isPositive();

            case ENDORSEMENT, ENDORSEMENT_REVERSAL -> true;

            case CANCELLATION ->
                amount.isNegative() || amount.isZero();

            case CANCELLATION_REVERSAL ->
                amount.isPositive() || amount.isZero();

            case ADJUSTMENT -> !amount.isZero();
        };
    }

    public void validateAmount(Money amount) {

        if (!allowsAmount(amount)) {
            throw new BusinessException(
                    ErrorCode.INVALID_PREMIUM_MOVEMENT,
                    "Invalid amount for movement type: " + this);
        }
    }

    public boolean isAdjustment() {
        return this == ADJUSTMENT;
    }

    public boolean isReversal() {
        return this == ENDORSEMENT_REVERSAL || this == CANCELLATION_REVERSAL;
    }

    public boolean requiresRelatedMovement() {
        return isAdjustment() || isReversal();
    }
}