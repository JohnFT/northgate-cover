package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Latest cancellation request with its status evaluated for a date. */
public record PolicyCancellationView(
        UUID cancellationId,
        PolicyCancellationStatus status,
        LocalDate effectiveDate,
        Instant requestedAt,
        UUID requestedBy,
        String reason,
        Instant withdrawnAt,
        UUID withdrawnBy,
        String withdrawalReason) {
}
