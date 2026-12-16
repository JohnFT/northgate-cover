
package com.northgate.insurance.identity.internal.domain.valueobjects;

public record PasswordPolicy(
        int minimumLength,
        int maximumLength) {
    public PasswordPolicy {
        if (minimumLength < 1) {
            throw new IllegalArgumentException(
                    "Minimum password length must be positive");
        }

        if (maximumLength < minimumLength) {
            throw new IllegalArgumentException(
                    "Maximum length cannot be less than minimum length");
        }
    }

    public void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException(
                    "Password is required");
        }

        int length = rawPassword.codePointCount(
                0,
                rawPassword.length());

        if (length < minimumLength) {
            throw new IllegalArgumentException(
                    "Password must contain at least "
                            + minimumLength + " characters");
        }

        if (length > maximumLength) {
            throw new IllegalArgumentException(
                    "Password cannot exceed "
                            + maximumLength + " characters");
        }
    }
}