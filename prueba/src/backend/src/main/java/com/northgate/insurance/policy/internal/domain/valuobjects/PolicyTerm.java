package com.northgate.insurance.policy.internal.domain.valuobjects;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public record PolicyTerm(LocalDate startDate, LocalDate endDate) {
    public PolicyTerm {
        Objects.requireNonNull(startDate);
        Objects.requireNonNull(endDate);

        LocalDate expectedEndDate = startDate.plusYears(1).minusDays(1);

        if (!endDate.equals(expectedEndDate)) {
            throw new IllegalArgumentException(
                    "Policy term must be exactly twelve months");
        }
    }

    public static PolicyTerm create(LocalDate startDate) {
        Objects.requireNonNull(startDate);
        return new PolicyTerm(startDate, startDate.plusYears(1).minusDays(1));
    }

    public boolean contains(LocalDate date) {
        Objects.requireNonNull(date);

        return !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    public boolean isExpired(LocalDate date) {
        Objects.requireNonNull(date);
        return date.isAfter(endDate);
    }

    public boolean isPending(LocalDate date) {
        Objects.requireNonNull(date);
        return date.isBefore(startDate);
    }

    public long totalDays() {
        return ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    public long remainingDays(LocalDate effectiveDate) {
        Objects.requireNonNull(effectiveDate);

        if (!contains(effectiveDate)) {
            throw new IllegalArgumentException("Effective date must be within the policy term");
        }

        return ChronoUnit.DAYS.between(effectiveDate, endDate) + 1;
    }

}
