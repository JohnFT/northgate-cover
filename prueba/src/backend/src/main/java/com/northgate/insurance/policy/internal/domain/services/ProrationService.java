package com.northgate.insurance.policy.internal.domain.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyTerm;
import com.northgate.insurance.shared.Money;

public final class ProrationService {

    public Money calculateEndorsement(Money previousAnnualPremium, Money newAnnualPremium, PolicyTerm policyTerm,
            LocalDate effectiveDate) {

        Objects.requireNonNull(previousAnnualPremium);
        Objects.requireNonNull(newAnnualPremium);

        Money premiumDifference = newAnnualPremium.subtract(previousAnnualPremium);

        return prorate(
                premiumDifference,
                policyTerm,
                effectiveDate);

    }

    private Money prorate(Money amount, PolicyTerm policyTerm, LocalDate effectiveDate) {
        Objects.requireNonNull(amount);
        Objects.requireNonNull(policyTerm);
        Objects.requireNonNull(effectiveDate);

        long totalDays = policyTerm.totalDays();

        long remainingDays = policyTerm.remainingDays(effectiveDate);
        int scale = amount.currency().getDefaultFractionDigits();

        BigDecimal prorateAmount = amount.amount().multiply(BigDecimal.valueOf(remainingDays))
                .divide(BigDecimal.valueOf(totalDays), scale, RoundingMode.HALF_UP);

        return new Money(prorateAmount, amount.currency());

    }

    public Money calculateCancellation(
            Money annualPremium,
            PolicyTerm policyTerm,
            LocalDate effectiveDate) {

        Objects.requireNonNull(annualPremium);
        Objects.requireNonNull(policyTerm);
        Objects.requireNonNull(effectiveDate);

        if (!annualPremium.isPositive()) {
            throw new IllegalArgumentException(
                    "Annual premium must be positive");
        }

        if (!policyTerm.contains(effectiveDate)) {
            throw new IllegalArgumentException(
                    "Cancellation date must be within policy term");
        }

        long totalDays = policyTerm.totalDays();
        long remainingDays = policyTerm.remainingDays(effectiveDate);

        BigDecimal refund = annualPremium.amount()
                .multiply(BigDecimal.valueOf(remainingDays))
                .divide(
                        BigDecimal.valueOf(totalDays),
                        annualPremium.currency().getDefaultFractionDigits(),
                        RoundingMode.HALF_UP)
                .negate();

        return new Money(refund, annualPremium.currency());
    }

}
