package com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators;

import java.util.Objects;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;

import com.northgate.insurance.identity.internal.adapter.security.jwt.JwtClaims;

public class JwtTokenTypeValidator
        implements OAuth2TokenValidator<Jwt> {

    private final String expectedKeyId;

    public JwtTokenTypeValidator(String expectedKeyId) {

        this.expectedKeyId = Objects.requireNonNull(expectedKeyId);

        if (expectedKeyId.isBlank()) {

            throw new IllegalArgumentException(
                    "Expected key ID cannot be blank");
        }
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        var headers = jwt.getHeaders();

        var algorithm = headers.get("alg");
        var tokenType = headers.get(
                JwtClaims.TOKEN_TYPE_HEADER);
        var keyId = headers.get("kid");

        if (!SignatureAlgorithm.RS256.getName()
                .equals(algorithm)) {

            return failure(
                    "Invalid token signature algorithm");
        }

        if (!JwtClaims.ACCESS_TOKEN_TYPE
                .equals(tokenType)) {

            return failure(
                    "Invalid token type");
        }

        if (!expectedKeyId.equals(keyId)) {

            return failure(
                    "Invalid token signing key identifier");
        }

        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult failure(
            String description) {

        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(
                        "invalid_token",
                        description,
                        null));
    }
}