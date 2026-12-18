package com.northgate.simple.ledger.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.shared.dto.MoneyResponse;

/** PremiumMovement of the main backend. */
public record MovementResponse(UUID movementId, String type, MoneyResponse amount, LocalDate effectiveDate,
        Integer policyVersionNumber, UUID cancellationId, UUID relatedMovementId, String reason, Instant createdAt,
        UUID performedBy, long aggregateVersion) {
}
