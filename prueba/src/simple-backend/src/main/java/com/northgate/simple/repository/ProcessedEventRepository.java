package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Events of the main backend already applied (consumer idempotency). */
@Repository
public class ProcessedEventRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ProcessedEventRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return false when the event was already recorded */
    public boolean record(UUID eventId, String routingKey, Instant at) {
        return jdbc.update("""
                INSERT INTO processed_events (event_id, routing_key, processed_at) VALUES (:id, :key, :at)
                ON CONFLICT (event_id) DO NOTHING
                """, new MapSqlParameterSource().addValue("id", eventId).addValue("key", routingKey)
                .addValue("at", ts(at))) == 1;
    }
}
