package com.northgate.insurance.ledger.internal.domain.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.ledger.api.models.MovementType;
import com.northgate.insurance.ledger.internal.domain.valueobjects.MovementId;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public record PremiumMovement(
        MovementId id,
        UUID policyId,
        MovementType type,
        Money amount,
        LocalDate effectiveDate,
        Instant createdAt,
        UserId performedBy,
        String reason,
        Long policyVersionNumber,
        UUID cancellationId,
        MovementId relatedMovementId,
        long aggregateVersion) {

    public PremiumMovement {

        Objects.requireNonNull(id);
        Objects.requireNonNull(policyId);
        Objects.requireNonNull(type);
        Objects.requireNonNull(amount);
        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(performedBy);
        Objects.requireNonNull(reason);

        reason = reason.strip();

        if (reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Movement reason is required");
        }

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException(
                    "Invalid aggregate version");
        }

        if (policyVersionNumber != null
                && (policyVersionNumber < 1
                        || policyVersionNumber > aggregateVersion)) {

            throw new BusinessException(
                    ErrorCode.INVALID_PREMIUM_MOVEMENT,
                    "Invalid policy version number");
        }

        type.validateAmount(amount);

        validateReferences(
                type,
                policyVersionNumber,
                cancellationId,
                relatedMovementId);

        if (id.equals(relatedMovementId)) {
            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Movement cannot reference itself");
        }
    }

    private static void validateReferences(
            MovementType type,
            Long policyVersionNumber,
            UUID cancellationId,
            MovementId relatedMovementId) {

        if (type.requiresRelatedMovement()
                && relatedMovementId == null) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Related movement is required");
        }

        if (!type.requiresRelatedMovement()
                && relatedMovementId != null) {

            throw new BusinessException(
                    ErrorCode.INVALID_MOVEMENT_REFERENCE,
                    "Related movement is not allowed");
        }

        switch (type) {
            case ISSUE -> {

                if (!Long.valueOf(1L).equals(policyVersionNumber)
                        || cancellationId != null) {

                    throw new BusinessException(
                            ErrorCode.INVALID_MOVEMENT_REFERENCE,
                            "Invalid issuance references");
                }
            }

            case ENDORSEMENT, ENDORSEMENT_REVERSAL -> {

                if (policyVersionNumber == null
                        || policyVersionNumber < 2
                        || cancellationId != null) {

                    throw new BusinessException(
                            ErrorCode.INVALID_MOVEMENT_REFERENCE,
                            "Invalid endorsement references");
                }
            }

            case CANCELLATION, CANCELLATION_REVERSAL -> {

                if (cancellationId == null
                        || policyVersionNumber != null) {

                    throw new BusinessException(
                            ErrorCode.INVALID_MOVEMENT_REFERENCE,
                            "Invalid cancellation references");
                }
            }

            case ADJUSTMENT -> {
                // Related movement is validated above.
            }
        }
    }

    public static PremiumMovement create(
            UUID policyId,
            MovementType type,
            Money amount,
            LocalDate effectiveDate,
            Instant createdAt,
            UserId performedBy,
            String reason,
            Long policyVersionNumber,
            UUID cancellationId,
            MovementId relatedMovementId,
            long aggregateVersion) {

        return new PremiumMovement(
                MovementId.generate(),
                policyId,
                type,
                amount,
                effectiveDate,
                createdAt,
                performedBy,
                reason,
                policyVersionNumber,
                cancellationId,
                relatedMovementId,
                aggregateVersion);
    }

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