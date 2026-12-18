package com.northgate.simple.sync.repository;

import com.northgate.simple.sync.entity.CurrentOutboxMessage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The main backend's outbox, never deleted: the full history of its quotes and policies. */
public interface CurrentOutboxRepository extends JpaRepository<CurrentOutboxMessage, UUID> {

    /** Next page of quote/policy events after the given position, in the order they happened. */
    @Query(value = """
            SELECT * FROM write_model.outbox_messages
            WHERE schema_version = 2 AND (routing_key LIKE 'quote.%' OR routing_key LIKE 'policy.%')
              AND (occurred_at, aggregate_id, aggregate_version, event_sequence)
                  > (:occurredAt, :aggregateId, :aggregateVersion, :eventSequence)
            ORDER BY occurred_at, aggregate_id, aggregate_version, event_sequence
            LIMIT :limit
            """, nativeQuery = true)
    List<CurrentOutboxMessage> findPageAfter(@Param("occurredAt") Instant occurredAt,
            @Param("aggregateId") UUID aggregateId, @Param("aggregateVersion") long aggregateVersion,
            @Param("eventSequence") int eventSequence, @Param("limit") int limit);

    /** Quote/policy events in an older envelope schema, which the import does not understand. */
    @Query(value = """
            SELECT count(*) FROM write_model.outbox_messages
            WHERE schema_version <> 2 AND (routing_key LIKE 'quote.%' OR routing_key LIKE 'policy.%')
            """, nativeQuery = true)
    long countOtherSchemas();
}
