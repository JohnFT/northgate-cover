package com.northgate.insurance.platform.internal.adapters.out.persistence.entities;

import java.time.Duration;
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

    @Column(name = "version_event_count", updatable = false)
    private Integer versionEventCount;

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

        if (!event.isSealed()) {
            throw new IllegalArgumentException(
                    "Integration event " + event.eventId()
                            + " has no version event count");
        }

        this.eventId = event.eventId();
        this.eventType = event.eventType();
        this.schemaVersion = event.schemaVersion();
        this.aggregateType = event.aggregateType();
        this.aggregateId = event.aggregateId();
        this.aggregateVersion = event.aggregateVersion();
        this.eventSequence = event.eventSequence();
        this.versionEventCount = event.versionEventCount();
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

    public Integer getVersionEventCount() {
        return versionEventCount;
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

    public boolean hasExpiredLease(Instant now) {
        Objects.requireNonNull(now);

        return status == OutboxStatus.PROCESSING
                && lockedUntil != null
                && !lockedUntil.isAfter(now);
    }

    public boolean canBeClaimed(Instant now) {
        Objects.requireNonNull(now);

        boolean pendingAndReady = status == OutboxStatus.PENDING
                && nextAttemptAt != null
                && !nextAttemptAt.isAfter(now);

        return pendingAndReady || hasExpiredLease(now);
    }

    public UUID claim(Instant now, Duration leaseDuration) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(leaseDuration);

        if (leaseDuration.isNegative() || leaseDuration.isZero()) {
            throw new IllegalArgumentException(
                    "Lease duration must be positive");
        }

        if (!canBeClaimed(now)) {
            throw new IllegalStateException(
                    "Outbox message cannot be claimed");
        }

        this.status = OutboxStatus.PROCESSING;
        this.claimToken = UUID.randomUUID();
        this.lockedUntil = now.plus(leaseDuration);
        this.nextAttemptAt = null;
        this.attempts++;

        return this.claimToken;
    }

    private void validateClaim(UUID token, Instant now) {
        Objects.requireNonNull(token);
        Objects.requireNonNull(now);

        if (status != OutboxStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Outbox message is not processing");
        }

        if (!token.equals(claimToken)) {
            throw new IllegalStateException(
                    "Invalid outbox claim token");
        }

        if (lockedUntil == null || !lockedUntil.isAfter(now)) {
            throw new IllegalStateException(
                    "Outbox message lease has expired");
        }
    }

    private void releaseClaim() {
        this.claimToken = null;
        this.lockedUntil = null;
    }

    public void markAsPublished(UUID token, Instant now) {
        validateClaim(token, now);

        this.status = OutboxStatus.PUBLISHED;
        this.publishedAt = now;
        this.nextAttemptAt = null;
        this.lastError = null;

        releaseClaim();
    }

    public void scheduleRetry(
            UUID token,
            Instant now,
            Instant nextAttemptAt,
            String error) {
        validateClaim(token, now);
        Objects.requireNonNull(nextAttemptAt);
        Objects.requireNonNull(error);

        if (!nextAttemptAt.isAfter(now)) {
            throw new IllegalArgumentException(
                    "Next attempt must be in the future");
        }

        this.status = OutboxStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = error;

        releaseClaim();
    }

    public void markAsFailed(
            UUID token,
            Instant now,
            String error) {
        validateClaim(token, now);
        Objects.requireNonNull(error);

        this.status = OutboxStatus.FAILED;
        this.lastError = error;
        this.nextAttemptAt = null;

        releaseClaim();
    }

    /**
     * Manual replay of a FAILED message (ADR 0004, "Manual replay"). The event
     * content is never touched (the database trigger enforces it); only the
     * publication state is reset: PENDING, attempts back to 0 so the full
     * retry budget applies again, available immediately. The previous error is
     * kept until the next attempt overwrites it, and is copied into the
     * replay audit record by the caller.
     */
    public void replay(Instant now) {
        Objects.requireNonNull(now);

        if (status != OutboxStatus.FAILED) {
            throw new IllegalStateException(
                    "Only failed outbox messages can be replayed");
        }

        this.status = OutboxStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = now;
        this.publishedAt = null;

        releaseClaim();
    }

    public IntegrationEvent toIntegrationEvent() {
        return new IntegrationEvent(
                eventId,
                eventType,
                schemaVersion,
                aggregateType,
                aggregateId,
                aggregateVersion,
                eventSequence,
                versionEventCount,
                occurredAt,
                correlationId,
                causationId,
                routingKey,
                payload);
    }

    public boolean isClaimOwnedBy(UUID token, Instant now) {
        Objects.requireNonNull(token);
        Objects.requireNonNull(now);

        return status == OutboxStatus.PROCESSING
                && token.equals(claimToken)
                && lockedUntil != null
                && lockedUntil.isAfter(now);
    }

    public void failExhaustedAttempts(
            Instant now,
            int maxAttempts) {
        Objects.requireNonNull(now);

        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "Maximum attempts must be positive");
        }

        boolean eligible = status == OutboxStatus.PENDING
                || hasExpiredLease(now);

        if (!eligible || attempts < maxAttempts) {
            throw new IllegalStateException(
                    "Outbox message has not exhausted its attempts");
        }

        this.status = OutboxStatus.FAILED;
        this.nextAttemptAt = null;
        this.lastError = "Maximum publication attempts exhausted";

        releaseClaim();
    }
}