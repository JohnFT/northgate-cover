package com.northgate.insurance.policy.internal.application.commands.cancel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record CancelPolicyResult(

        UUID policyId,

        UUID cancellationId,

        long aggregateVersion,

        LocalDate effectiveDate,

        String status,

        BigDecimal refund,

        BigDecimal financialImpact,

        String currency

) {

    public CancelPolicyResult {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                cancellationId,
                "Cancellation ID is required");

        Objects.requireNonNull(
                effectiveDate,
                "Effective date is required");

        Objects.requireNonNull(
                status,
                "Policy status is required");

        Objects.requireNonNull(
                refund,
                "Refund is required");

        Objects.requireNonNull(
                financialImpact,
                "Financial impact is required");

        Objects.requireNonNull(
                currency,
                "Currency is required");

        if (aggregateVersion < 2) {

            throw new IllegalArgumentException(
                    "Invalid aggregate version");
        }

        if (!status.equals("CANCELLED")
                && !status.equals("CANCELLATION_SCHEDULED")) {

            throw new IllegalArgumentException(
                    "Invalid cancellation result status");
        }

        if (refund.signum() > 0) {

            throw new IllegalArgumentException(
                    "Cancellation refund cannot be positive");
        }

        if (!currency.matches("[A-Z]{3}")) {

            throw new IllegalArgumentException(
                    "Invalid currency code");
        }
    }
}