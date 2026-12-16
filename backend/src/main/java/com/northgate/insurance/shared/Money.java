package com.northgate.insurance.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

public record Money(BigDecimal amount,
                Currency currency) {

        public Money {
                if (amount == null) {
                        throw new IllegalArgumentException("Amount is required");
                }

                if (currency == null) {
                        throw new IllegalArgumentException("Currency us requierd");
                }

                int scale = currency.getDefaultFractionDigits();

                if (scale < 0) {
                        throw new IllegalArgumentException("Unsupported currency");
                }

                amount = amount.setScale(scale, RoundingMode.HALF_UP);
        }

        public static Money zero(Currency currency) {
                return new Money(BigDecimal.ZERO, currency);
        }

        public Money add(Money other) {
                validateSameCurrency(other);

                return new Money(amount.add(other.amount()), currency);
        }

        public Money subtract(Money other) {
                validateSameCurrency(other);

                return new Money(
                                amount.subtract(other.amount()),
                                currency);
        }

        public Money multiply(BigDecimal factor) {
                if (factor == null) {
                        throw new IllegalArgumentException(
                                        "Factor is required");
                }

                return new Money(
                                amount.multiply(factor),
                                currency);
        }

        public Money negate() {
                return new Money(amount.negate(), currency);
        }

        public boolean isPositive() {
                return amount.signum() > 0;
        }

        public boolean isNegative() {
                return amount.signum() < 0;
        }

        public boolean isZero() {
                return amount.signum() == 0;
        }

        private void validateSameCurrency(Money other) {
                if (other == null) {
                        throw new IllegalArgumentException(
                                        "Money is required");
                }

                if (!currency.equals(other.currency())) {
                        throw new IllegalArgumentException(
                                        "Currency mismatch");
                }
        }
}
