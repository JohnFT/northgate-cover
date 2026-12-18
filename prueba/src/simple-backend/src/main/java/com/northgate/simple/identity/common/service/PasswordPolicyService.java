package com.northgate.simple.identity.common.service;

import org.springframework.stereotype.Component;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.shared.exception.ApiException;

/** Length rule of the main backend, counted in code points. */
@Component
public class PasswordPolicyService {

    private final int minimum;
    private final int maximum;

    public PasswordPolicyService(SimpleProperties properties) {
        this.minimum = properties.passwords().minimumLength();
        this.maximum = properties.passwords().maximumLength();
    }

    public void validate(String password) {
        if (password == null || password.isBlank()) {
            throw ApiException.invalid("PASSWORD_POLICY_VIOLATION", "Password is required");
        }
        int length = password.codePointCount(0, password.length());
        if (length < minimum) {
            throw ApiException.invalid("PASSWORD_POLICY_VIOLATION",
                    "Password must contain at least " + minimum + " characters");
        }
        if (length > maximum) {
            throw ApiException.invalid("PASSWORD_POLICY_VIOLATION", "Password cannot exceed " + maximum + " characters");
        }
    }
}
