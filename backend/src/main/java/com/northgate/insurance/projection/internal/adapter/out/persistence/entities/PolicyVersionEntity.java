package com.northgate.insurance.projection.internal.adapter.out.persistence.entities;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Row of {@code read_model.policy_version_view} (JDBC-mapped, adapter only). */
public record PolicyVersionEntity(
        UUID policyId,
        long versionNumber,
        Long previousVersionNumber,
        BigDecimal insuredValue,
        BigDecimal annualPremium,
        String currency,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID createdBy,
        String reason,
        long aggregateVersion,
        UUID eventId,
        Instant projectedAt) {
}
