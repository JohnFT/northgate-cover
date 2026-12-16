package com.northgate.insurance.platform.internal.adapters.out.persistence.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.OutboxMessageEntity;

public interface OutboxJpaRepository extends Repository<OutboxMessageEntity, UUID> {
        Optional<OutboxMessageEntity> findById(UUID eventID);

        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        WHERE (status = 'PENDING' AND next_attempt_at <= :now )
                        OR (status = 'PROCESSING' AND locked_until <= :now )
                        ORDER BY occurred_at, event_id
                        LIMIT :batchSize
                        FOR UPDATE SKIP LOCKED
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findAvailableMessagesForUpdate(@Param("now") Instant now,
                        @Param("batchSize") int batchSize);
}
