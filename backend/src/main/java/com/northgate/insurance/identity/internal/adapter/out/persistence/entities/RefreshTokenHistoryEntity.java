package com.northgate.insurance.identity.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "refresh_token_history", schema = "write_model")
public class RefreshTokenHistoryEntity {

    @Id
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "consumed_at", nullable = false, updatable = false)
    private Instant consumedAt;

    @Column(name = "original_expires_at", nullable = false, updatable = false)
    private Instant originalExpiresAt;

    @Column(name = "aggregate_version", nullable = false, updatable = false)
    private long aggregateVersion;

    protected RefreshTokenHistoryEntity() {
        // Required by JPA
    }

    public RefreshTokenHistoryEntity(
            String tokenHash,
            UUID sessionId,
            Instant consumedAt,
            Instant originalExpiresAt,
            long aggregateVersion) {

        this.tokenHash = tokenHash;
        this.sessionId = sessionId;
        this.consumedAt = consumedAt;
        this.originalExpiresAt = originalExpiresAt;
        this.aggregateVersion = aggregateVersion;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public Instant getOriginalExpiresAt() {
        return originalExpiresAt;
    }

    public long getAggregateVersion() {
        return aggregateVersion;
    }
}