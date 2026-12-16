package com.northgate.insurance.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Currency;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Money Value Object")
public class MoneyTest {
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Currency USD = Currency.getInstance("USD");

    private Money money(String amount) {
        return new Money(new BigDecimal(amount), EUR);
    }

    @Test
    void shouldCreateMoneyWithTowDecimalPlaces() {
        BigDecimal amount = new BigDecimal("150");
        Money money = new Money(amount, EUR);

        assertEquals(new BigDecimal("150.00"), money.amount());
        assertEquals(EUR, money.currency());
    }

    @Nested
    @DisplayName("Money creation")
    class CreationTests {

        @Test
        void shouldNormalizeAmountToCurrencyScale() {
            // Given
            BigDecimal amount = new BigDecimal("150");

            // When
            Money result = new Money(amount, EUR);

            // Then
            assertEquals(
                    new BigDecimal("150.00"),
                    result.amount());

            assertEquals(EUR, result.currency());
        }

        @Test
        void shouldRejectNullAmount() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new Money(null, EUR));
        }

        @Test
        void shouldRejectNullCurrency() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new Money(new BigDecimal("150"), null));
        }

        @Test
        void shouldAllowNegativeAmount() {
            Money result = money("-150");

            assertEquals(
                    new BigDecimal("-150.00"),
                    result.amount());
        }

        @Test
        void shouldAllowZeroAmount() {
            Money result = money("0");

            assertEquals(
                    new BigDecimal("0.00"),
                    result.amount());
        }
    }

    @Nested
    @DisplayName("Precision and rounding")
    class PrecisionTests {

        @Test
        void shouldRoundHalfUp() {
            Money result = money("150.125");

            assertEquals(
                    new BigDecimal("150.13"),
                    result.amount());
        }

        @Test
        void shouldRoundDownBelowHalf() {
            Money result = money("150.124");

            assertEquals(
                    new BigDecimal("150.12"),
                    result.amount());
        }

        @Test
        void shouldRoundNegativeAmountUsingHalfUp() {
            Money result = money("-150.125");

            assertEquals(
                    new BigDecimal("-150.13"),
                    result.amount());
        }

        @Test
        void shouldSupportCurrencyWithoutDecimalPlaces() {
            Currency jpy = Currency.getInstance("JPY");

            Money result = new Money(
                    new BigDecimal("150.50"),
                    jpy);

            assertEquals(
                    new BigDecimal("151"),
                    result.amount());
        }

        @Test
        void shouldSupportCurrencyWithThreeDecimalPlaces() {
            Currency kwd = Currency.getInstance("KWD");

            Money result = new Money(
                    new BigDecimal("150.1235"),
                    kwd);

            assertEquals(
                    new BigDecimal("150.124"),
                    result.amount());
        }
    }

    @Nested
    @DisplayName("Addition")
    class AdditionTests {

        @Test
        void shouldAddAmountsWithSameCurrency() {
            // Given
            Money first = money("100");
            Money second = money("50");

            // When
            Money result = first.add(second);

            // Then
            assertEquals(money("150"), result);
        }

        @Test
        void shouldAddNegativeAmount() {
            Money first = money("100");
            Money second = money("-50");

            Money result = first.add(second);

            assertEquals(money("50"), result);
        }

        @Test
        void shouldRejectAdditionWithDifferentCurrencies() {
            Money first = money("100");

            Money second = new Money(
                    new BigDecimal("50"),
                    USD);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> first.add(second));
        }

        @Test
        void shouldRejectNullOperand() {
            Money first = money("100");

            assertThrows(
                    IllegalArgumentException.class,
                    () -> first.add(null));
        }
    }

    @Nested
    @DisplayName("Subtraction")
    class SubtractionTests {

        @Test
        void shouldSubtractAmountsWithSameCurrency() {
            Money first = money("100");
            Money second = money("50");

            Money result = first.subtract(second);

            assertEquals(money("50"), result);
        }

        @Test
        void shouldAllowNegativeResult() {
            Money first = money("50");
            Money second = money("100");

            Money result = first.subtract(second);

            assertEquals(money("-50"), result);
        }

        @Test
        void shouldReturnZeroWhenAmountsAreEqual() {
            Money first = money("100");
            Money second = money("100");

            Money result = first.subtract(second);

            assertEquals(money("0"), result);
        }

        @Test
        void shouldRejectSubtractionWithDifferentCurrencies() {
            Money first = money("100");

            Money second = new Money(
                    new BigDecimal("50"),
                    USD);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> first.subtract(second));
        }

        @Test
        void shouldRejectNullOperand() {
            Money first = money("100");

            assertThrows(
                    IllegalArgumentException.class,
                    () -> first.subtract(null));
        }
    }

    @Nested
    @DisplayName("Multiplication")
    class MultiplicationTests {

        @Test
        void shouldMultiplyByDecimalFactor() {
            Money original = money("100");

            Money result = original.multiply(
                    new BigDecimal("1.10"));

            assertEquals(money("110"), result);
        }

        @Test
        void shouldRoundMultiplicationResult() {
            Money original = money("100.01");

            Money result = original.multiply(
                    new BigDecimal("1.50"));

            assertEquals(money("150.02"), result);
        }

        @Test
        void shouldMultiplyByZero() {
            Money original = money("100");

            Money result = original.multiply(
                    BigDecimal.ZERO);

            assertEquals(money("0"), result);
        }

        @Test
        void shouldMultiplyByNegativeFactor() {
            Money original = money("100");

            Money result = original.multiply(
                    new BigDecimal("-1"));

            assertEquals(money("-100"), result);
        }

        @Test
        void shouldRejectNullFactor() {
            Money original = money("100");

            assertThrows(
                    IllegalArgumentException.class,
                    () -> original.multiply(null));
        }
    }

    @Nested
    @DisplayName("Value equality")
    class EqualityTests {

        @Test
        void shouldBeEqualWhenAmountAndCurrencyAreEqual() {
            Money first = money("100");
            Money second = money("100");

            assertEquals(first, second);
        }

        @Test
        void shouldBeEqualRegardlessOfOriginalScale() {
            Money first = money("100.0");
            Money second = money("100.00");

            assertEquals(first, second);
        }

        @Test
        void shouldNotBeEqualWhenAmountsAreDifferent() {
            Money first = money("100");
            Money second = money("200");

            assertNotEquals(first, second);
        }

        @Test
        void shouldNotBeEqualWhenCurrenciesAreDifferent() {
            Money first = money("100");

            Money second = new Money(
                    new BigDecimal("100"),
                    USD);

            assertNotEquals(first, second);
        }

        @Test
        void shouldHaveSameHashCodeWhenValuesAreEqual() {
            Money first = money("100.0");
            Money second = money("100.00");

            assertEquals(
                    first.hashCode(),
                    second.hashCode());
        }
    }

    @Nested
    @DisplayName("Immutability")
    class ImmutabilityTests {

        @Test
        void shouldNotModifyOriginalAmountAfterAddition() {
            Money original = money("100");

            Money result = original.add(money("50"));

            assertEquals(money("100"), original);
            assertEquals(money("150"), result);
            assertNotSame(original, result);
        }

        @Test
        void shouldNotModifyOriginalAmountAfterSubtraction() {
            Money original = money("100");

            Money result = original.subtract(money("50"));

            assertEquals(money("100"), original);
            assertEquals(money("50"), result);
            assertNotSame(original, result);
        }

        @Test
        void shouldNotModifyOriginalAmountAfterMultiplication() {
            Money original = money("100");

            Money result = original.multiply(
                    new BigDecimal("2"));

            assertEquals(money("100"), original);
            assertEquals(money("200"), result);
            assertNotSame(original, result);
        }
    }
}