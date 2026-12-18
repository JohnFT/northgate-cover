package com.northgate.insurance.platform.internal.adapters.out.persistence.repositories;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.northgate.insurance.platform.internal.adapters.out.persistence.entities.OutboxMessageEntity;
import com.northgate.insurance.platform.internal.adapters.out.persistence.enums.OutboxStatus;

import jakarta.persistence.LockModeType;

public interface OutboxJpaRepository
                extends JpaRepository<OutboxMessageEntity, UUID> {

        /**
         * Claimable messages, oldest first. {@code SKIP LOCKED} lets concurrent
         * publishers (threads or instances) claim different rows without
         * waiting on each other. FAILED and PUBLISHED rows are never claimable:
         * a FAILED message only comes back through an explicit replay.
         */
        // Events of one change share occurred_at: keep each aggregate's version/sequence
        // order when publishing (the simple backend's import relies on it).
        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        WHERE attempts < :maxAttempts
                          AND (
                              (
                                  status = 'PENDING'
                                  AND next_attempt_at <= :dueBy
                              )
                              OR
                              (
                                  status = 'PROCESSING'
                                  AND locked_until <= :now
                              )
                          )
                        ORDER BY occurred_at, aggregate_id, aggregate_version, event_sequence, event_id
                        LIMIT :batchSize
                        FOR UPDATE SKIP LOCKED
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findAvailableMessagesForUpdate(
                        @Param("now") Instant now,
                        @Param("dueBy") Instant dueBy,
                        @Param("batchSize") int batchSize,
                        @Param("maxAttempts") int maxAttempts);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                        SELECT message
                        FROM OutboxMessageEntity message
                        WHERE message.eventId = :eventId
                        """)
        Optional<OutboxMessageEntity> findByIdForUpdate(
                        @Param("eventId") UUID eventId);

        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        WHERE attempts >= :maxAttempts
                          AND (
                              status = 'PENDING'
                              OR (
                                  status = 'PROCESSING'
                                  AND locked_until <= :now
                              )
                          )
                        ORDER BY occurred_at, event_id
                        LIMIT :batchSize
                        FOR UPDATE SKIP LOCKED
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findExhaustedMessagesForUpdate(
                        @Param("now") Instant now,
                        @Param("maxAttempts") int maxAttempts,
                        @Param("batchSize") int batchSize);

        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        WHERE status = 'FAILED'
                        ORDER BY occurred_at, event_id
                        LIMIT :limit
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findFailed(@Param("limit") int limit);

        /** Rows: status, count. Served by the partial status indexes except PUBLISHED. */
        @Query(value = """
                        SELECT status, COUNT(*)
                        FROM write_model.outbox_messages
                        GROUP BY status
                        """, nativeQuery = true)
        List<Object[]> countByStatus();

        @Query("""
                        SELECT MIN(message.occurredAt)
                        FROM OutboxMessageEntity message
                        WHERE message.status IN :statuses
                        """)
        Instant findOldestOccurredAt(@Param("statuses") Collection<OutboxStatus> statuses);

        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        ORDER BY occurred_at, event_id
                        LIMIT :limit
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findHistoryFirst(@Param("limit") int limit);

        @Query(value = """
                        SELECT *
                        FROM write_model.outbox_messages
                        WHERE (occurred_at, event_id) > (:occurredAt, :eventId)
                        ORDER BY occurred_at, event_id
                        LIMIT :limit
                        """, nativeQuery = true)
        List<OutboxMessageEntity> findHistoryAfter(
                        @Param("occurredAt") Instant occurredAt,
                        @Param("eventId") UUID eventId,
                        @Param("limit") int limit);
}
