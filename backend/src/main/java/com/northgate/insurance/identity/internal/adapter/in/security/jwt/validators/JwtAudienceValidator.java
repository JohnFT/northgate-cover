package com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators;

import java.util.Objects;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

public class JwtAudienceValidator
        implements OAuth2TokenValidator<Jwt> {

    private final String expectedAudience;

    public JwtAudienceValidator(String expectedAudience) {

        this.expectedAudience = Objects.requireNonNull(expectedAudience);

        if (expectedAudience.isBlank()) {

            throw new IllegalArgumentException(
                    "Expected audience cannot be blank");
        }
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        var audiences = jwt.getAudience();

        if (audiences != null
                && audiences.contains(expectedAudience)) {

            return OAuth2TokenValidatorResult.success();
        }

        var error = new OAuth2Error(
                "invalid_token",
                "Invalid token audience",
                null);

        return OAuth2TokenValidatorResult.failure(error);
    }
}