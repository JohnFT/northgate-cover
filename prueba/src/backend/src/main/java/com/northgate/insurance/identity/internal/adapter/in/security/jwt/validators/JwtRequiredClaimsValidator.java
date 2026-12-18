package com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import com.northgate.insurance.identity.internal.adapter.security.jwt.JwtClaims;

public class JwtRequiredClaimsValidator
        implements OAuth2TokenValidator<Jwt> {

    private final Clock clock;

    private final Duration accessTokenTtl;

    private final Duration clockSkew;

    public JwtRequiredClaimsValidator(
            Clock clock,
            Duration accessTokenTtl,
            Duration clockSkew) {

        this.clock = Objects.requireNonNull(clock);
        this.accessTokenTtl = Objects.requireNonNull(accessTokenTtl);
        this.clockSkew = Objects.requireNonNull(clockSkew);

        if (accessTokenTtl.isNegative()
                || accessTokenTtl.isZero()) {

            throw new IllegalArgumentException(
                    "Access token TTL must be positive");
        }

        if (clockSkew.isNegative()
                || clockSkew.compareTo(accessTokenTtl) >= 0) {

            throw new IllegalArgumentException(
                    "Invalid clock skew");
        }
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        if (!isValidUuid(jwt.getClaims().get(JwtClaims.SUBJECT))) {

            return failure("Invalid token subject");
        }

        if (!isValidUuid(jwt.getClaims().get(JwtClaims.SESSION_ID))) {

            return failure("Invalid session identifier");
        }

        if (!isValidUuid(jwt.getClaims().get(JwtClaims.TOKEN_ID))) {

            return failure("Invalid token identifier");
        }

        var issuedAt = jwt.getIssuedAt();
        var expiresAt = jwt.getExpiresAt();

        if (issuedAt == null || expiresAt == null) {

            return failure("Missing required token timestamps");
        }

        if (!expiresAt.isAfter(issuedAt)) {

            return failure("Invalid token expiration");
        }

        var now = clock.instant();

        if (issuedAt.isAfter(now.plus(clockSkew))) {

            return failure("Token issued in the future");
        }

        var tokenLifetime = Duration.between(
                issuedAt,
                expiresAt);

        if (tokenLifetime.compareTo(accessTokenTtl) > 0) {

            return failure("Token lifetime exceeds maximum TTL");
        }

        var notBefore = jwt.getNotBefore();

        if (notBefore != null
                && !notBefore.isBefore(expiresAt)) {

            return failure("Invalid token validity period");
        }

        return OAuth2TokenValidatorResult.success();
    }

    private boolean isValidUuid(Object claim) {

        if (!(claim instanceof String value)) {
            return false;
        }

        try {

            var uuid = UUID.fromString(value);

            return uuid.toString().equalsIgnoreCase(value);

        } catch (IllegalArgumentException exception) {

            return false;
        }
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