package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Row of {@code read_model.premium_movement_view} (JDBC-mapped, adapter only). */
public record PremiumMovementEntity(
        UUID movementId,
        UUID policyId,
        String movementType,
        BigDecimal amount,
        String currency,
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
}
