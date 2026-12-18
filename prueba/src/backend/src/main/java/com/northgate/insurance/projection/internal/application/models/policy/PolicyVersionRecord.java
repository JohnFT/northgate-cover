package com.northgate.insurance.projection.internal.application.models.policy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.Money;

/**
 * Immutable contractual version of a policy ({@code policy_version_view}).
 *
 * @param previousVersionNumber null for version 1; for an endorsement, the
 *                              version in force on its effective date
 */
public record PolicyVersionRecord(
        UUID policyId,
        long versionNumber,
        Long previousVersionNumber,
        Money insuredValue,
        Money annualPremium,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID createdBy,
        String reason,
        long aggregateVersion,
        UUID eventId,
        Instant projectedAt, Instant withdrawnAt, UUID withdrawnBy, String withdrawalReason) {
    public PolicyVersionRecord(
        UUID policyId,
        long versionNumber,
        Long previousVersionNumber,
        Money insuredValue,
        Money annualPremium,
        LocalDate effectiveDate,
        Instant createdAt,
        UUID createdBy,
        String reason,
        long aggregateVersion,
        UUID eventId,
        Instant projectedAt) {
        this(policyId, versionNumber, previousVersionNumber, insuredValue, annualPremium, effectiveDate, createdAt, createdBy, reason, aggregateVersion, eventId, projectedAt, null, null, null);
    }


    public PolicyVersionRecord {
        Objects.requireNonNull(policyId, "Policy ID is required");
        Objects.requireNonNull(insuredValue, "Insured value is required");
        Objects.requireNonNull(annualPremium, "Annual premium is required");
        Objects.requireNonNull(effectiveDate, "Effective date is required");
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(createdBy, "Creator is required");
        Objects.requireNonNull(reason, "Reason is required");
        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(projectedAt, "Projection time is required");

        if (versionNumber < 1) {
            throw new IllegalArgumentException("Version number must be positive");
        }

        if ((versionNumber == 1) != (previousVersionNumber == null)) {
            throw new IllegalArgumentException("Only version 1 has no previous version");
        }

        if (!insuredValue.currency().equals(annualPremium.currency())) {
            throw new IllegalArgumentException("Version amounts must share one currency");
        }
    }

    public boolean isEffectiveOn(LocalDate date) {
        return withdrawnAt == null && !date.isBefore(effectiveDate);
    }
}
