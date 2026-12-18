package com.northgate.insurance.identity.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "authentication_sessions", schema = "write_model")
public class AuthenticationSessionEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "refresh_token_hash", nullable = false, length = 64)
    private String refreshTokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "refresh_token_expires_at", nullable = false)
    private Instant refreshTokenExpiresAt;

    @Column(name = "last_refreshed_at")
    private Instant lastRefreshedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by")
    private UUID revokedBy;

    @Column(name = "revocation_reason", length = 100)
    private String revocationReason;

    @Column(name = "version", nullable = false)
    private long version;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    protected AuthenticationSessionEntity() {
        // Required by JPA
    }

    public AuthenticationSessionEntity(
            UUID id,
            UUID userId,
            String refreshTokenHash,
            Instant createdAt,
            Instant expiresAt,
            Instant refreshTokenExpiresAt,
            Instant lastRefreshedAt,
            Instant revokedAt,
            UUID revokedBy,
            String revocationReason,
            long version) {

        this.id = id;
        this.userId = userId;
        this.refreshTokenHash = refreshTokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.refreshTokenExpiresAt = refreshTokenExpiresAt;
        this.lastRefreshedAt = lastRefreshedAt;
        this.revokedAt = revokedAt;
        this.revokedBy = revokedBy;
        this.revocationReason = revocationReason;
        this.version = version;
    }

    public void update(
            String refreshTokenHash,
            Instant refreshTokenExpiresAt,
            Instant lastRefreshedAt,
            Instant revokedAt,
            UUID revokedBy,
            String revocationReason,
            long version) {

        this.refreshTokenHash = refreshTokenHash;
        this.refreshTokenExpiresAt = refreshTokenExpiresAt;
        this.lastRefreshedAt = lastRefreshedAt;
        this.revokedAt = revokedAt;
        this.revokedBy = revokedBy;
        this.revocationReason = revocationReason;
        this.version = version;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getRefreshTokenHash() {
        return refreshTokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRefreshTokenExpiresAt() {
        return refreshTokenExpiresAt;
    }

    public Instant getLastRefreshedAt() {
        return lastRefreshedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getRevokedBy() {
        return revokedBy;
    }

    public String getRevocationReason() {
        return revocationReason;
    }

    public long getVersion() {
        return version;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }
}