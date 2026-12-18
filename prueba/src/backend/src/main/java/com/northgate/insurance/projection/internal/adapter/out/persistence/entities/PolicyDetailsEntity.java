package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Row of {@code read_model.policy_details} (JDBC-mapped, adapter only). */
public record PolicyDetailsEntity(
        UUID policyId,
        String marketId,
        int marketVersion,
        UUID issuedBy,
        String issueReason,
        UUID cancellationId,
        String cancellationStatus,
        LocalDate cancellationEffectiveDate,
        Instant cancellationRequestedAt,
        UUID cancellationRequestedBy,
        String cancellationReason,
        Instant cancellationWithdrawnAt,
        UUID cancellationWithdrawnBy,
        String cancellationWithdrawalReason,
        long aggregateVersion,
        Instant projectedAt) {
}
