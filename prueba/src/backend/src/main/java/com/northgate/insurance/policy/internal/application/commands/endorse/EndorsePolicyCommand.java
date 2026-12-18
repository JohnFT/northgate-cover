package com.northgate.insurance.policy.internal.application.commands.endorse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public record EndorsePolicyCommand(

        UUID policyId,

        BigDecimal insuredValue,

        LocalDate effectiveDate,

        UserId performedBy,

        String reason

) {

    public EndorsePolicyCommand {

        Objects.requireNonNull(
                policyId,
                "Policy ID is required");

        Objects.requireNonNull(
                insuredValue,
                "Insured value is required");

        Objects.requireNonNull(
                effectiveDate,
                "Effective date is required");

        Objects.requireNonNull(
                performedBy,
                "Performed by is required");

        Objects.requireNonNull(
                reason,
                "Reason is required");

        if (insuredValue.signum() <= 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value must be positive");
        }

        if (reason.isBlank()) {

            throw new IllegalArgumentException(
                    "Reason cannot be blank");
        }

        reason = reason.strip();
    }
}