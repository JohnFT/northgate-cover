package com.northgate.insurance.identity.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Security timestamps normalized to PostgreSQL {@code TIMESTAMPTZ} precision
 * (microseconds), so that a session reloaded from the database compares equal
 * to the instants used when it was created, and expiration is evaluated
 * against exactly the persisted instants.
 */
public final class SecurityTimestamps {

    private SecurityTimestamps() {
    }

    public static Instant now(Clock clock) {

        return Objects.requireNonNull(clock, "Clock is required")
                .instant()
                .truncatedTo(ChronoUnit.MICROS);
    }
}
