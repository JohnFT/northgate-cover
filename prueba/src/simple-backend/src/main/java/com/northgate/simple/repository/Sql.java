package com.northgate.simple.repository;

import java.sql.Timestamp;
import java.time.Instant;

/** Conversions for SQL parameters. */
final class Sql {

    private Sql() {
    }

    static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
