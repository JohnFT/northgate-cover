package com.northgate.insurance.policy.internal.domain.valuobjects;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record PolicyNumber(String value) {
    private static final Pattern FORMAT = Pattern.compile("^POL-[1-9][0-9]{3}-[0-9]{6,}$");
    private static final long MAX_SEQUENCE = 9_999_999_999L;

    public PolicyNumber {
        Objects.requireNonNull(value);

        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid policy number format");
        }

        if (value.substring(9).chars().allMatch(c -> c == '0')) {
            throw new IllegalArgumentException(
                    "Policy sequence must be positive");
        }
    }

    public static PolicyNumber of(String value) {
        return new PolicyNumber(value);
    }

    public static PolicyNumber generate(
            int year,
            long sequence) {

        if (year < 1000 || year > 9999) {
            throw new IllegalArgumentException(
                    "Invalid issuance year");
        }

        if (sequence < 1) {
            throw new IllegalArgumentException(
                    "Policy sequence must be positive");
        }

        return new PolicyNumber(
                String.format(
                        Locale.ROOT,
                        "POL-%04d-%06d",
                        year,
                        sequence));
    }

    @Override
    public String toString() {
        return value;
    }
}
