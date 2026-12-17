package com.northgate.insurance.projection.internal.application.models.payloads;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

/** Shared checks for decoded payloads. Failures surface as payload errors. */
final class PayloadValidation {

    private PayloadValidation() {
    }

    static <T> T required(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }

    static String requiredText(String value, String field) {
        required(value, field);

        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }

        return value;
    }

    static BigDecimal positive(BigDecimal value, String field) {
        required(value, field);

        if (value.signum() <= 0) {
            throw new IllegalArgumentException(field + " must be positive");
        }

        return value;
    }

    static Currency requireCurrency(String code) {
        requiredText(code, "currency");
        return Currency.getInstance(code);
    }
}
