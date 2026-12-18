package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.event.OutboxEvent;

@Repository
public class OutboxRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public OutboxRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(OutboxEvent event) {
        jdbc.update("""
                INSERT INTO outbox (event_id, routing_key, body, created_at)
                VALUES (:id, :routingKey, :body, :createdAt)
                """, new MapSqlParameterSource().addValue("id", event.eventId())
                .addValue("routingKey", event.routingKey()).addValue("body", event.body())
                .addValue("createdAt", ts(event.createdAt())));
    }

    /** Oldest first; locked rows are skipped so two instances never send the same row at once. */
    public List<OutboxEvent> lockPending(int limit) {
        return jdbc.query("""
                SELECT * FROM outbox WHERE published_at IS NULL
                ORDER BY created_at, event_id LIMIT :limit FOR UPDATE SKIP LOCKED
                """, new MapSqlParameterSource("limit", limit),
                (rs, n) -> new OutboxEvent(rs.getObject("event_id", UUID.class), rs.getString("routing_key"),
                        rs.getString("body"), rs.getTimestamp("created_at").toInstant()));
    }

    public void markPublished(UUID eventId, Instant at) {
        jdbc.update("UPDATE outbox SET published_at = :at WHERE event_id = :id",
                new MapSqlParameterSource().addValue("id", eventId).addValue("at", ts(at)));
    }

    public boolean contains(UUID eventId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM outbox WHERE event_id = :id)",
                new MapSqlParameterSource("id", eventId), Boolean.class));
    }

    public List<String> routingKeys() {
        return jdbc.getJdbcTemplate().queryForList("SELECT routing_key FROM outbox ORDER BY created_at, event_id",
                String.class);
    }
}
