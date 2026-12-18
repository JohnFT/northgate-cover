package com.northgate.simple.defaults.controllers;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

/** The authenticated user id (token subject). */
final class Actor {

    private Actor() {
    }

    static UUID of(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
