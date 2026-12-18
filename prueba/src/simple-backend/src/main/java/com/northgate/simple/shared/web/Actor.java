package com.northgate.simple.shared.web;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

/** The authenticated user id (token subject). */
public final class Actor {

    private Actor() {
    }

    public static UUID of(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
