package com.northgate.insurance.policy.internal.application.commands.withdraw;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record WithdrawCancellationResult(

        UUID policyId,

        UUID cancellationId,

        long aggregateVersion,

        LocalDate cancellationEffectiveDate,

        String status,

        BigDecimal reversalAmount,

        BigDecimal financialImpact,

        String currency

) {

    public WithdrawCancellationResult {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                cancellationId,
                "Cancellation ID is required");

        Objects.requireNonNull(
                cancellationEffectiveDate,
                "Cancellation effective date is required");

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

        if (!status.equals("ACTIVE")) {

            throw new IllegalArgumentException(
                    "Policy must be active after cancellation withdrawal");
        }

        if (reversalAmount.signum() < 0) {

            throw new IllegalArgumentException(
                    "Reversal amount cannot be negative");
        }

        if (!currency.matches("[A-Z]{3}")) {

            throw new IllegalArgumentException(
                    "Invalid currency code");
        }
    }
}