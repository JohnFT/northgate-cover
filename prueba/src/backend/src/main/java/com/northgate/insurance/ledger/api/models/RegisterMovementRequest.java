package com.northgate.insurance.ledger.api.models;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

public record RegisterMovementRequest(UUID policyId,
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
    public RegisterMovementRequest {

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
    }
}
