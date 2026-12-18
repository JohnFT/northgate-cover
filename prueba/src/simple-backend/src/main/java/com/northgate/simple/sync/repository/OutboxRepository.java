package com.northgate.simple.sync.repository;

import com.northgate.simple.sync.entity.OutboxEvent;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /** In the order they were written; locked rows are skipped so two instances never send the same row at once. */
    @Query(value = """
            SELECT * FROM simple.outbox WHERE published_at IS NULL
            ORDER BY position LIMIT :limit FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockPending(@Param("limit") int limit);
}
