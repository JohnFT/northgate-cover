package com.northgate.insurance.policy.internal.domain.models;

import java.time.LocalDate;
import java.util.Objects;

import com.northgate.insurance.shared.Money;

public record ExpectedEndorsementPremium(

        long policyVersionNumber,

        LocalDate effectiveDate,

        Money previousAnnualPremium,

        Money annualPremium,

        Money expectedAmount,

        boolean excludedByCancellation

) {

    public ExpectedEndorsementPremium {

        if (policyVersionNumber < 2) {
            throw new IllegalArgumentException(
                    "Expected endorsement must reference "
                            + "a non-initial policy version");
        }

        Objects.requireNonNull(effectiveDate);
        Objects.requireNonNull(previousAnnualPremium);
        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(expectedAmount);

        if (!previousAnnualPremium.currency()
                .equals(annualPremium.currency())
                || !annualPremium.currency()
                        .equals(expectedAmount.currency())) {

            throw new IllegalArgumentException(
                    "Premium currency mismatch");
        }

        if (!previousAnnualPremium.isPositive()
                || !annualPremium.isPositive()) {

            throw new IllegalArgumentException(
                    "Annual premiums must be positive");
        }

        if (excludedByCancellation
                && !expectedAmount.isZero()) {

            throw new IllegalArgumentException(
                    "Excluded endorsement must have "
                            + "zero expected amount");
        }
    }

    public Money annualPremiumDifference() {

        return annualPremium.subtract(
                previousAnnualPremium);
    }

    public boolean isCharge() {

        return expectedAmount.isPositive();
    }

    public boolean isRefund() {

        return expectedAmount.isNegative();
    }

    public boolean isNeutral() {

        return expectedAmount.isZero();
    }
}