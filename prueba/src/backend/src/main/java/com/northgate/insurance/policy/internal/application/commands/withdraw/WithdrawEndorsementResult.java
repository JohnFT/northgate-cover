package com.northgate.insurance.policy.internal.application.commands.withdraw;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record WithdrawEndorsementResult(

        UUID policyId,

        long versionNumber,

        long aggregateVersion,

        LocalDate endorsementEffectiveDate,

        String status,

        BigDecimal reversalAmount,

        BigDecimal financialImpact,

        String currency

) {

    public WithdrawEndorsementResult {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                versionNumber,
                "Endorsement ID is required");

        Objects.requireNonNull(
                endorsementEffectiveDate,
                "Endorsement effective date is required");

        Objects.requireNonNull(
                status,
                "Policy status is required");

        Objects.requireNonNull(
                reversalAmount,
                "Reversal amount is required");

        Objects.requireNonNull(
                financialImpact,
                "Financial impact is required");

        Objects.requireNonNull(
                currency,
                "Currency is required");

        if (aggregateVersion < 3) {

            throw new IllegalArgumentException(
                    "Invalid aggregate version");
        }

        if (!currency.matches("[A-Z]{3}")) {

            throw new IllegalArgumentException(
                    "Invalid currency code");
        }
    }
}