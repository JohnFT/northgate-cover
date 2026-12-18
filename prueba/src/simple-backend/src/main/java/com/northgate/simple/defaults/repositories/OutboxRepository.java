package com.northgate.simple.defaults.repositories;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.northgate.simple.defaults.models.entity.OutboxEvent;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /** Oldest first; locked rows are skipped so two instances never send the same row at once. */
    @Query(value = """
            SELECT * FROM simple.outbox WHERE published_at IS NULL
            ORDER BY created_at, event_id LIMIT :limit FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockPending(@Param("limit") int limit);
}
