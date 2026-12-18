package com.northgate.simple.identity.base.controller;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.northgate.simple.config.SimpleProperties;

import jakarta.servlet.http.HttpServletRequest;

/** The northgate_refresh cookie: HttpOnly, scoped to /api/auth, like the main backend's. */
@Component
public class RefreshCookie {

    private final SimpleProperties.Cookie settings;
    private final Clock clock;

    public RefreshCookie(SimpleProperties properties, Clock clock) {
        this.settings = properties.cookie();
        this.clock = clock;
    }

    public String create(String token, Instant expiresAt) {
        long seconds = Math.max(1, Duration.between(clock.instant(), expiresAt).toSeconds());
        return build(token, Duration.ofSeconds(seconds));
    }

    public String clear() {
        return build("", Duration.ZERO);
    }

    /** The cookie value; null when missing or sent twice (ambiguous). */
    public String read(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        String value = null;
        for (var cookie : request.getCookies()) {
            if (settings.name().equals(cookie.getName())) {
                if (value != null) {
                    return null;
                }
                value = cookie.getValue();
            }
        }
        return value;
    }

    private String build(String value, Duration maxAge) {
        return ResponseCookie.from(settings.name(), value)
                .httpOnly(true)
                .secure(settings.secure())
                .sameSite(settings.sameSite())
                .path(settings.path())
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
