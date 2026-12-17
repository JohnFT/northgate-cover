package com.northgate.insurance.policy.internal.application.commands.issue;

import java.util.Objects;
import java.util.UUID;

public record IssuePolicyResult(

        UUID policyId,

        String policyNumber,

        UUID quoteId,

        long aggregateVersion

) {

    public IssuePolicyResult {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                policyNumber,
                "Policy number is required");

        Objects.requireNonNull(
                quoteId,
                "Quote ID is required");

        if (policyNumber.isBlank()) {

            throw new IllegalArgumentException(
                    "Policy number cannot be blank");
        }

        if (aggregateVersion < 1) {

            throw new IllegalArgumentException(
                    "Aggregate version must be positive");
        }
    }
}