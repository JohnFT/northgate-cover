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
        Instant projectedAt, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {
    public PolicyVersionEntity(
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
        this(policyId, versionNumber, previousVersionNumber, insuredValue, annualPremium, currency, effectiveDate, createdAt, createdBy, reason, aggregateVersion, eventId, projectedAt, null, null, null);
    }

}
