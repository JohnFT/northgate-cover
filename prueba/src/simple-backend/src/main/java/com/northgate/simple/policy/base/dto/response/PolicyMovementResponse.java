package com.northgate.simple.policy.base.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.northgate.simple.shared.dto.MoneyResponse;

/** The premium movement a policy command recorded. */
public record PolicyMovementResponse(UUID id, String type, MoneyResponse amount, LocalDate effectiveDate,
        Integer policyVersionNumber, UUID cancellationId, UUID relatedMovementId, String reason, Instant createdAt) {
}
