package com.northgate.insurance.platform.internal.adapters.out.persistence.entities;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "audit_events", schema = "write_model")
public class AuditEventEntity {

    @Id
    @Column(name = "event_id", updatable = false)
    private UUID eventId;

    @Column(name = "aggregate_type", nullable = false, updatable = false, length = 100)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "aggregate_version", nullable = false, updatable = false)
    private long aggregateVersion;

    @Column(name = "action", nullable = false, updatable = false, length = 100)
    private String action;

    @Column(name = "performed_by", updatable = false, length = 150)
    private String performedBy;

    @Column(name = "reason", updatable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, String> metadata = new HashMap<>();

    protected AuditEventEntity() {
    }

    public AuditEventEntity(
            UUID eventId,
            String aggregateType,
            UUID aggregateId,
            long aggregateVersion,
            String action,
            String performedBy,
            String reason,
            Instant occurredAt,
            Map<String, String> metadata) {

        this.eventId = eventId;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.aggregateVersion = aggregateVersion;
        this.action = action;
        this.performedBy = performedBy;
        this.reason = reason;
        this.occurredAt = occurredAt;
        this.metadata = new HashMap<>(metadata);
    }

    public UUID getEventId() {
        return eventId;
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

    public String getAction() {
        return action;
    }

    public String getPerformedBy() {
        return performedBy;
    }

    public String getReason() {
        return reason;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Map<String, String> getMetadata() {
        return Map.copyOf(metadata);
    }
}
