package com.northgate.insurance.identity.internal.adapter.in.web.cookies;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.springframework.http.ResponseCookie;

import com.northgate.insurance.identity.internal.adapter.configuration.AuthenticationCookieProperties;
import com.northgate.insurance.identity.internal.application.models.RefreshToken;

import jakarta.servlet.http.HttpServletRequest;

public class RefreshTokenCookieService {

    private final AuthenticationCookieProperties properties;

    private final Clock clock;

    public RefreshTokenCookieService(
            AuthenticationCookieProperties properties,
            Clock clock) {

        this.properties = Objects.requireNonNull(properties);
        this.clock = Objects.requireNonNull(clock);
    }

    public ResponseCookie create(
            RefreshToken refreshToken,
            Instant expiresAt) {

        Objects.requireNonNull(refreshToken);
        Objects.requireNonNull(expiresAt);

        var remaining = Duration.between(
                clock.instant(),
                expiresAt);

        if (remaining.isNegative()
                || remaining.isZero()
                || remaining.toSeconds() == 0) {

            throw new IllegalArgumentException(
                    "Cannot create an expired refresh token cookie");
        }

        return buildCookie(
                refreshToken.value(),
                Duration.ofSeconds(remaining.toSeconds()));
    }

    public ResponseCookie clear() {

        return buildCookie(
                "",
                Duration.ZERO);
    }

    public Optional<RefreshToken> extract(
            HttpServletRequest request) {

        Objects.requireNonNull(request);

        var cookies = request.getCookies();

        if (cookies == null) {

            return Optional.empty();
        }

        String tokenValue = null;

        for (var cookie : cookies) {

            if (!properties.name().equals(cookie.getName())) {

                continue;
            }

            if (tokenValue != null) {

                // Reject ambiguous duplicate cookies.
                return Optional.empty();
            }

            tokenValue = cookie.getValue();

            if (tokenValue == null || tokenValue.isBlank()) {

                return Optional.empty();
            }
        }

        if (tokenValue == null) {

            return Optional.empty();
        }

        try {

            return Optional.of(
                    new RefreshToken(tokenValue));

        } catch (IllegalArgumentException exception) {

            return Optional.empty();
        }
    }

    private ResponseCookie buildCookie(
            String value,
            Duration maxAge) {

        return ResponseCookie
                .from(properties.name(), value)
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite(properties.sameSite())
                .path(properties.path())
                .maxAge(maxAge)
                .build();
    }
}