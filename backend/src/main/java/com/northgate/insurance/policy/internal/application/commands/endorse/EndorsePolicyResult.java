package com.northgate.insurance.policy.internal.application.commands.endorse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record EndorsePolicyResult(

        UUID policyId,

        long versionNumber,

        long aggregateVersion,

        LocalDate effectiveDate,

        BigDecimal annualPremium,

        BigDecimal financialImpact,

        String currency

) {

    public EndorsePolicyResult {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                effectiveDate,
                "Effective date is required");

        Objects.requireNonNull(
                annualPremium,
                "Annual premium is required");

        Objects.requireNonNull(
                financialImpact,
                "Financial impact is required");

        Objects.requireNonNull(
                currency,
                "Currency is required");

        if (versionNumber < 2) {

            throw new IllegalArgumentException(
                    "Endorsement version must be at least 2");
        }

        if (aggregateVersion < versionNumber) {

            throw new IllegalArgumentException(
                    "Invalid aggregate version");
        }

        if (annualPremium.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Annual premium must be positive");
        }

        if (!currency.matches("[A-Z]{3}")) {

            throw new IllegalArgumentException(
                    "Invalid currency code");
        }
    }
}