package com.northgate.insurance.policy.internal.application.commands.cancel;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.user.api.models.UserId;

public record CancelPolicyCommand(

        UUID policyId,

        LocalDate effectiveDate,

        UserId performedBy,

        String reason

) {

    public CancelPolicyCommand {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                effectiveDate,
                "Effective date is required");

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