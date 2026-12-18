package com.northgate.simple.identity.common.entity;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * Password and roles of a user, in the main backend's tables and with its rules:
 * the normal hash and, separately, a temporary one with an expiry; signing in
 * with the temporary password activates it and forces a change.
 */
@Entity
@Table(schema = "write_model", name = "user_credentials")
public class UserCredentials {

    @Id
    private UUID userId;
    private String passwordHash;
    private int failedAttempts;
    private Instant lockedUntil;
    private Instant passwordChangedAt;
    private Instant createdAt;
    private String temporaryPasswordHash;
    private Instant temporaryPasswordExpiresAt;
    private boolean passwordChangeRequired;
    private long version;
    private long persistenceVersion;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "write_model", name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    private Set<String> roles = new LinkedHashSet<>();

    protected UserCredentials() {
    }

    /** New credentials: an unusable normal hash plus a temporary password valid until {@code expiresAt}. */
    public UserCredentials(UUID userId, String unusableHash, String temporaryHash, Instant expiresAt,
            Set<String> roles, Instant now) {
        this.userId = userId;
        this.passwordHash = unusableHash;
        this.temporaryPasswordHash = temporaryHash;
        this.temporaryPasswordExpiresAt = expiresAt;
        this.roles = new LinkedHashSet<>(roles);
        this.passwordChangedAt = now;
        this.createdAt = now;
        this.version = 1;
    }

    public boolean locked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public boolean hasValidTemporaryPassword(Instant now) {
        return temporaryPasswordHash != null && now.isBefore(temporaryPasswordExpiresAt);
    }

    /** The temporary password becomes the password, and it must be changed. */
    public void activateTemporaryPassword() {
        passwordHash = temporaryPasswordHash;
        temporaryPasswordHash = null;
        temporaryPasswordExpiresAt = null;
        passwordChangeRequired = true;
        touch();
    }

    /** A reset password: replaces any previous temporary one, the current password still works. */
    public void issueTemporaryPassword(String hash, Instant expiresAt) {
        temporaryPasswordHash = hash;
        temporaryPasswordExpiresAt = expiresAt;
        touch();
    }

    public void changePassword(String hash, Instant now) {
        passwordHash = hash;
        passwordChangedAt = now;
        passwordChangeRequired = false;
        temporaryPasswordHash = null;
        temporaryPasswordExpiresAt = null;
        touch();
    }

    private void touch() {
        version++;
        persistenceVersion++;
    }

    public UUID userId() { return userId; }
    public String passwordHash() { return passwordHash; }
    public String temporaryPasswordHash() { return temporaryPasswordHash; }
    public Instant temporaryPasswordExpiresAt() { return temporaryPasswordExpiresAt; }
    public boolean passwordChangeRequired() { return passwordChangeRequired; }
    public Set<String> roles() { return Set.copyOf(roles); }
}
