package com.northgate.insurance.policy.internal.domain.entities;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import com.northgate.insurance.rating.api.models.InsuredValue;
import com.northgate.insurance.shared.Money;
import com.northgate.insurance.user.api.models.UserId;

public record PolicyVersion(long versionNumber,
        InsuredValue insuredValue,
        Money annualPremium,
        LocalDate effectiveDate,
        Instant createdAt,
        UserId createdBy,
        String reason, Instant withdrawnAt, UserId withdrawnBy, String withdrawalReason) {
    public PolicyVersion(long versionNumber, InsuredValue insuredValue, Money annualPremium,
            LocalDate effectiveDate, Instant createdAt, UserId createdBy, String reason) {
        this(versionNumber, insuredValue, annualPremium, effectiveDate, createdAt, createdBy, reason, null, null, null);
    }

    public PolicyVersion {

        Objects.requireNonNull(insuredValue);
        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(createdBy);
        Objects.requireNonNull(reason);

        if (versionNumber < 1) {
            throw new IllegalArgumentException(
                    "Version number must be positive");
        }

        if (!annualPremium.isPositive()) {
            throw new IllegalArgumentException(
                    "Annual premium must be positive");
        }

        if (!insuredValue.currency()
                .equals(annualPremium.currency())) {

            throw new IllegalArgumentException(
                    "Insured value and premium must have the same currency");
        }

        reason = reason.strip();

        if (reason.isBlank()) {
            throw new IllegalArgumentException(
                    "Version reason must not be blank");
        }

    }

    public boolean isInitialVersion() {
        return versionNumber == 1;
    }

    public boolean isEffectiveOn(LocalDate date) {

        Objects.requireNonNull(date);

        return withdrawnAt == null && !date.isBefore(effectiveDate);
    }
}
