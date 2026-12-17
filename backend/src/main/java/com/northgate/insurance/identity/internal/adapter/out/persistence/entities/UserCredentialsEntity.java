package com.northgate.insurance.identity.internal.adapter.out.persistence.entities;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.northgate.insurance.identity.api.models.Role;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "user_credentials", schema = "write_model")
public class UserCredentialsEntity {
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false, length = 512, name = "password_hash")
    private String passwordHash;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "user_roles", schema = "write_model", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 50)
    private Set<Role> roles = new HashSet<>();

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Column(name = "temporary_password_hash", length = 512)
    private String temporaryPasswordHash;

    @Column(name = "temporary_password_expires_at")
    private Instant temporaryPasswordExpiresAt;

    @Column(name = "password_change_required", nullable = false)
    private boolean passwordChangeRequired;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "version", nullable = false)
    private long version;

    @Version
    @Column(name = "persistence_version", nullable = false)
    private Long persistenceVersion;

    public UserCredentialsEntity(UUID userId, String passwordHash, Set<Role> roles, int failedAttempts,
            Instant lockedUntil, Instant passwordChangedAt, String temporaryPasswordHash,
            Instant temporaryPasswordExpiresAt, boolean passwordChangeRequired, Instant createdAt, long version) {
        this.userId = userId;
        this.passwordHash = passwordHash;
        this.roles = roles;
        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
        this.passwordChangedAt = passwordChangedAt;
        this.temporaryPasswordHash = temporaryPasswordHash;
        this.temporaryPasswordExpiresAt = temporaryPasswordExpiresAt;
        this.passwordChangeRequired = passwordChangeRequired;
        this.createdAt = createdAt;
        this.version = version;
    }

    protected UserCredentialsEntity() {
    }

    public UUID getUserId() {
        return userId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public String getTemporaryPasswordHash() {
        return temporaryPasswordHash;
    }

    public Instant getTemporaryPasswordExpiresAt() {
        return temporaryPasswordExpiresAt;
    }

    public boolean isPasswordChangeRequired() {
        return passwordChangeRequired;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }

    public Long getPersistenceVersion() {
        return persistenceVersion;
    }

    public void update(
            String passwordHash,
            Set<Role> roles,
            int failedAttempts,
            Instant lockedUntil,
            Instant passwordChangedAt,
            String temporaryPasswordHash,
            Instant temporaryPasswordExpiresAt,
            boolean passwordChangeRequired,
            long version) {
        this.passwordHash = passwordHash;

        this.roles.retainAll(roles);
        this.roles.addAll(roles);

        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
        this.passwordChangedAt = passwordChangedAt;
        this.temporaryPasswordHash = temporaryPasswordHash;
        this.temporaryPasswordExpiresAt = temporaryPasswordExpiresAt;
        this.passwordChangeRequired = passwordChangeRequired;
        this.version = version;
    }

}
