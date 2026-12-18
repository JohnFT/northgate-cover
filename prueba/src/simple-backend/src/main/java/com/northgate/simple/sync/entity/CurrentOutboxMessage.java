package com.northgate.simple.sync.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Read-only view of an event in the main backend's outbox (write_model.outbox_messages). */
@Entity
@Immutable
@Table(schema = "write_model", name = "outbox_messages")
public class CurrentOutboxMessage {

    @Id
    private UUID eventId;
    private String eventType;
    private int schemaVersion;
    private String aggregateType;
    private UUID aggregateId;
    private long aggregateVersion;
    private int eventSequence;
    private Integer versionEventCount;
    private Instant occurredAt;
    private UUID correlationId;
    private UUID causationId;
    private String routingKey;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String payload;

    protected CurrentOutboxMessage() {
    }

    public UUID eventId() { return eventId; }
    public String eventType() { return eventType; }
    public int schemaVersion() { return schemaVersion; }
    public String aggregateType() { return aggregateType; }
    public UUID aggregateId() { return aggregateId; }
    public long aggregateVersion() { return aggregateVersion; }
    public int eventSequence() { return eventSequence; }
    public Integer versionEventCount() { return versionEventCount; }
    public Instant occurredAt() { return occurredAt; }
    public UUID correlationId() { return correlationId; }
    public UUID causationId() { return causationId; }
    public String routingKey() { return routingKey; }
    public String payload() { return payload; }
}
