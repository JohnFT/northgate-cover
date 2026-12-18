package com.northgate.simple.bean.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Movement(UUID id, UUID policyId, String type, BigDecimal amount, String currency,
        LocalDate effectiveDate, Integer policyVersionNumber, UUID cancellationId, UUID relatedMovementId,
        String reason, Instant createdAt, UUID createdBy) {
}
