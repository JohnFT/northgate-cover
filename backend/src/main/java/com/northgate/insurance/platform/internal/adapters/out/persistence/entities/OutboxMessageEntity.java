package com.northgate.insurance.platform.internal.adapters.out.persistence.entities;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.northgate.insurance.platform.internal.adapters.out.persistence.enums.OutboxStatus;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "outbox_messages", schema = "write_model")
public class OutboxMessageEntity {

    @Id
    @Column(name = "event_id", updatable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 100)
    private String eventType;

    @Column(name = "schema_version", nullable = false, updatable = false)
    private int schemaVersion;

    @Column(name = "aggregate_type", nullable = false, updatable = false, length = 100)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "aggregate_version", nullable = false, updatable = false)
    private long aggregateVersion;

    @Column(name = "event_sequence", nullable = false, updatable = false)
    private int eventSequence;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "correlation_id", nullable = false, updatable = false)
    private UUID correlationId;

    @Column(name = "causation_id", nullable = false, updatable = false)
    private UUID causationId;

    @Column(name = "routing_key", nullable = false, updatable = false, length = 255)
    private String routingKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "claim_token")
    private UUID claimToken;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    protected OutboxMessageEntity() {
    }

    public OutboxMessageEntity(IntegrationEvent event) {

        Objects.requireNonNull(event);

        this.eventId = event.eventId();
        this.eventType = event.eventType();
        this.schemaVersion = event.schemaVersion();
        this.aggregateType = event.aggregateType();
        this.aggregateId = event.aggregateId();
        this.aggregateVersion = event.aggregateVersion();
        this.eventSequence = event.eventSequence();
        this.occurredAt = event.occurredAt();
        this.correlationId = event.correlationId();
        this.causationId = event.causationId();
        this.routingKey = event.routingKey();
        this.payload = event.payload();

        this.status = OutboxStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = event.occurredAt();
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public UUID getAggregateId() {
        return aggregateId;
    }

    public long getAggregateVersion() {
        return aggregateVersion;
    }

    public int getEventSequence() {
        return eventSequence;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public UUID getCausationId() {
        return causationId;
    }

    public String getRoutingKey() {
        return routingKey;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public UUID getClaimToken() {
        return claimToken;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }
}