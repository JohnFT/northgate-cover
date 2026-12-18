package com.northgate.insurance.ledger.api.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

public record MovementInformation(
        UUID movementId,
        UUID policyId,
        MovementType type,
        Money amount,
        LocalDate effectiveDate,
        Instant createdAt,
        UserId performedBy,
        String reason,
        Long policyVersionNumber,
        UUID cancellationId,
        UUID relatedMovementId,
        long aggregateVersion) {

    public boolean isCharge() {
        return amount.isPositive();
    }

    public boolean isRefund() {
        return amount.isNegative();
    }

    public boolean isNeutral() {
        return amount.isZero();
    }

    public boolean isAdjustment() {
        return type.isAdjustment();
    }

    public boolean isReversal() {
        return type.isReversal();
    }
}