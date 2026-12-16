package com.northgate.insurance.rating.api.models;

import java.math.BigDecimal;
import java.util.Currency;

import com.northgate.insurance.shared.Money;

public record InsuredValue(Money money) {
    public InsuredValue {
        if (money == null) {
            throw new IllegalArgumentException("Insured value is required");
        }
        if (!money.isPositive()) {
            throw new IllegalArgumentException("Insured valus must be positive");
        }
    }

    public static InsuredValue of(
            BigDecimal amount,
            Currency currency) {
        return new InsuredValue(
                new Money(amount, currency));
    }

    public BigDecimal amount() {
        return money.amount();
    }

    public Currency currency() {
        return money.currency();
    }
}
