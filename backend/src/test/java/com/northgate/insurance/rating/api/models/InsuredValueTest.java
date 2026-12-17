package com.northgate.insurance.rating.api.models;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.northgate.insurance.shared.Money;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

@DisplayName("Insured Value")
class InsuredValueTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Test
    void shouldCreateInsuredValue() {
        Money money = new Money(
                new BigDecimal("100000"),
                EUR);

        InsuredValue value = new InsuredValue(money);

        assertEquals(money, value.money());
    }

    @Test
    void shouldCreateInsuredValueUsingFactoryMethod() {
        InsuredValue value = InsuredValue.of(
                new BigDecimal("100000"),
                EUR);

        assertEquals(
                new BigDecimal("100000.00"),
                value.amount());

        assertEquals(EUR, value.currency());
    }

    @Test
    void shouldRejectNullMoney() {
        assertThrows(
                NullPointerException.class,
                () -> new InsuredValue(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0",
            "0.00",
            "-1",
            "-10000"
    })
    void shouldRejectNonPositiveAmount(String amount) {
        var exception = assertThrows(
                BusinessException.class,
                () -> InsuredValue.of(
                        new BigDecimal(amount),
                        EUR));

        assertEquals(
                ErrorCode.INVALID_INSURED_VALUE,
                exception.getCode());
    }

    @Test
    void shouldAcceptPositiveAmount() {
        assertDoesNotThrow(() -> InsuredValue.of(
                new BigDecimal("0.01"),
                EUR));
    }

    @Test
    void shouldBeEqualWhenMoneyIsEqual() {
        InsuredValue first = InsuredValue.of(
                new BigDecimal("10000"),
                EUR);

        InsuredValue second = InsuredValue.of(
                new BigDecimal("10000.00"),
                EUR);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenCurrenciesAreDifferent() {
        InsuredValue first = InsuredValue.of(
                new BigDecimal("10000"),
                EUR);

        InsuredValue second = InsuredValue.of(
                new BigDecimal("10000"),
                Currency.getInstance("USD"));

        assertNotEquals(first, second);
    }
}