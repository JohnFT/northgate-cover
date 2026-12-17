package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.Money;

/** Immutable premium movement ({@code premium_movement_view}). */
public record PremiumMovementRecord(
        UUID movementId,
        UUID policyId,
        PremiumMovementType type,
        Money amount,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID performedBy,
        String reason,
        Long policyVersionNumber,
        UUID cancellationId,
        UUID relatedMovementId,
        long aggregateVersion,
        UUID eventId,
        Instant projectedAt) {

    public PremiumMovementRecord {
        Objects.requireNonNull(movementId, "Movement ID is required");
        Objects.requireNonNull(policyId, "Policy ID is required");
        Objects.requireNonNull(type, "Movement type is required");
        Objects.requireNonNull(amount, "Amount is required");
        Objects.requireNonNull(effectiveDate, "Effective date is required");
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(performedBy, "Performer is required");
        Objects.requireNonNull(reason, "Reason is required");
        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(projectedAt, "Projection time is required");

        if (aggregateVersion < 1) {
            throw new IllegalArgumentException("Aggregate version must be positive");
        }
    }
}
