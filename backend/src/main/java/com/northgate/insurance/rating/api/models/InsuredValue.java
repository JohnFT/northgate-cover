package com.northgate.insurance.rating.api.models;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public record InsuredValue(Money money) {

    public InsuredValue {

        Objects.requireNonNull(
                money,
                "Insured value is required");

        if (!money.isPositive()) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value must be positive");
        }
    }

    public static InsuredValue of(
            BigDecimal amount,
            Currency currency) {

        Objects.requireNonNull(
                amount,
                "Insured value amount is required");

        if (amount.signum() <= 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_INSURED_VALUE,
                    "Insured value must be positive");
        }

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