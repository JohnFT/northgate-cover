package com.northgate.insurance.policy.internal.application.commands.withdraw;

import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.user.api.models.UserId;

public record WithdrawEndorsementCommand(

        UUID policyId, long versionNumber,

        UserId performedBy,

        String reason

) {

    public WithdrawEndorsementCommand {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                performedBy,
                "Performed by is required");

        Objects.requireNonNull(
                reason,
                "Reason is required");

        if (reason.isBlank()) {

            throw new IllegalArgumentException(
                    "Reason cannot be blank");
        }

        reason = reason.strip();
    }
}