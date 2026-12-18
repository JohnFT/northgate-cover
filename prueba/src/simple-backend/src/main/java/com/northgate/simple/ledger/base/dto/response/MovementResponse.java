package com.northgate.simple.ledger.base.dto.response;

import com.northgate.simple.shared.dto.MoneyResponse;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MovementResponse(UUID id, String type, MoneyResponse amount, LocalDate effectiveDate,
        Integer policyVersionNumber, UUID cancellationId, UUID relatedMovementId, String reason, Instant createdAt) {
}
