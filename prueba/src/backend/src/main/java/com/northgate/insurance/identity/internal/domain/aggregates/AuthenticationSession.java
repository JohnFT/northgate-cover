package com.northgate.insurance.identity.internal.domain.aggregates;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.enums.SessionStatus;
import com.northgate.insurance.identity.internal.domain.events.RefreshTokenRotated;
import com.northgate.insurance.identity.internal.domain.events.SessionCreated;
import com.northgate.insurance.identity.internal.domain.events.SessionRevoked;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionPolicy;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

public class AuthenticationSession {

    private final SessionId id;

    private final UserId userId;

    private final Instant createdAt;

    private final Instant expiresAt;

    private RefreshTokenHash refreshTokenHash;

    private Instant refreshTokenExpiresAt;

    private Instant lastRefreshedAt;

    private Instant revokedAt;

    private UserId revokedBy;

    private SessionRevocationReason revocationReason;

    private long version;

    private final long originalVersion;

    private final List<DomainEventInterface> domainEvents = new ArrayList<>();

    private AuthenticationSession(
            SessionId id,
            UserId userId,
            RefreshTokenHash refreshTokenHash,
            Instant createdAt,
            Instant expiresAt,
            Instant refreshTokenExpiresAt,
            Instant lastRefreshedAt,
            Instant revokedAt,
            UserId revokedBy,
            SessionRevocationReason revocationReason,
            long version,
            long originalVersion) {

        this.id = Objects.requireNonNull(id);
        this.userId = Objects.requireNonNull(userId);
        this.refreshTokenHash = Objects.requireNonNull(refreshTokenHash);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.refreshTokenExpiresAt = Objects.requireNonNull(refreshTokenExpiresAt);
        this.lastRefreshedAt = lastRefreshedAt;
        this.revokedAt = revokedAt;
        this.revokedBy = revokedBy;
        this.revocationReason = revocationReason;
        this.version = version;
        this.originalVersion = originalVersion;

        validateState();
    }

    public static AuthenticationSession create(
            UserId userId,
            RefreshTokenHash refreshTokenHash,
            SessionPolicy sessionPolicy,
            Instant now) {

        Objects.requireNonNull(sessionPolicy);
        Objects.requireNonNull(now);

        var expiresAt = sessionPolicy.calculateSessionExpiration(now);

        var refreshTokenExpiresAt = sessionPolicy.calculateRefreshTokenExpiration(
                now,
                expiresAt);

        var session = new AuthenticationSession(
                SessionId.generate(),
                userId,
                refreshTokenHash,
                now,
                expiresAt,
                refreshTokenExpiresAt,
                null,
                null,
                null,
                null,
                1,
                0);

        session.domainEvents.add(
                new SessionCreated(
                        UUID.randomUUID(),
                        session.id.value(),
                        session.version,
                        now,
                        userId,
                        refreshTokenExpiresAt,
                        expiresAt));

        return session;
    }

    public void rotateRefreshToken(
            RefreshTokenHash presentedTokenHash,
            RefreshTokenHash newTokenHash,
            SessionPolicy sessionPolicy,
            Instant now) {

        Objects.requireNonNull(presentedTokenHash);
        Objects.requireNonNull(newTokenHash);
        Objects.requireNonNull(sessionPolicy);
        Objects.requireNonNull(now);

        validateOperationTime(now);

        requireActive(now);

        if (!refreshTokenHash.equals(presentedTokenHash)) {

            throw new BusinessException(
                    ErrorCode.INVALID_REFRESH_TOKEN,
                    "Invalid refresh token");
        }

        if (refreshTokenHash.equals(newTokenHash)) {

            throw new IllegalArgumentException(
                    "Refresh token must be rotated");
        }

        var previousExpiration = refreshTokenExpiresAt;

        var newExpiration = sessionPolicy.calculateRefreshTokenExpiration(
                now,
                expiresAt);

        var nextVersion = Math.incrementExact(version);

        this.refreshTokenHash = newTokenHash;
        this.refreshTokenExpiresAt = newExpiration;
        this.lastRefreshedAt = now;
        this.version = nextVersion;

        domainEvents.add(
                new RefreshTokenRotated(
                        UUID.randomUUID(),
                        id.value(),
                        version,
                        now,
                        userId,
                        previousExpiration,
                        refreshTokenExpiresAt,
                        expiresAt));
    }

    /**
     * Revokes the session permanently. Revoking a session that is already
     * revoked or expired is a no-op and records no event, which makes the
     * operation idempotent.
     *
     * @param performedBy the responsible user, or {@code null} when the
     *                    revocation is system-initiated
     * @return {@code true} if this call revoked the session
     */
    public boolean revoke(
            UserId performedBy,
            SessionRevocationReason reason,
            Instant now) {

        Objects.requireNonNull(
                reason,
                "Session revocation reason is required");
        Objects.requireNonNull(now);

        validateOperationTime(now);

        if (getStatus(now).isTerminal()) {
            return false;
        }

        var nextVersion = Math.incrementExact(version);

        this.revokedAt = now;
        this.revokedBy = performedBy;
        this.revocationReason = reason;
        this.version = nextVersion;

        domainEvents.add(
                new SessionRevoked(
                        UUID.randomUUID(),
                        id.value(),
                        version,
                        now,
                        userId,
                        performedBy,
                        revocationReason));

        return true;
    }

    private void requireActive(Instant now) {

        switch (getStatus(now)) {

            case ACTIVE -> {
                // Operation allowed
            }

            case REVOKED -> throw new BusinessException(
                    ErrorCode.SESSION_REVOKED,
                    "Authentication session has been revoked");

            case EXPIRED -> throw new BusinessException(
                    ErrorCode.SESSION_EXPIRED,
                    "Authentication session has expired");
        }
    }

    /**
     * The instant at which the session stops being usable: the earlier of the
     * absolute session expiration and the current refresh token expiration.
     */
    public Instant getEffectiveExpiresAt() {

        return refreshTokenExpiresAt.isBefore(expiresAt)
                ? refreshTokenExpiresAt
                : expiresAt;
    }

    public SessionStatus getStatus(Instant now) {

        Objects.requireNonNull(now);

        if (now.isBefore(createdAt)) {

            throw new IllegalArgumentException(
                    "Evaluation time cannot precede session creation");
        }

        if (revokedAt != null) {
            return SessionStatus.REVOKED;
        }

        if (!now.isBefore(expiresAt)
                || !now.isBefore(refreshTokenExpiresAt)) {

            return SessionStatus.EXPIRED;
        }

        return SessionStatus.ACTIVE;
    }

    public boolean isActive(Instant now) {
        return getStatus(now) == SessionStatus.ACTIVE;
    }

    public boolean isNew() {
        return originalVersion == 0;
    }

    public boolean hasChanges() {
        return version > originalVersion;
    }

    public List<DomainEventInterface> pullDomainEvents() {

        var events = List.copyOf(domainEvents);

        domainEvents.clear();

        return events;
    }

    private void validateOperationTime(Instant now) {

        var lastOperationAt = lastRefreshedAt == null
                ? createdAt
                : lastRefreshedAt;

        if (revokedAt != null) {
            lastOperationAt = revokedAt;
        }

        if (now.isBefore(lastOperationAt)) {

            throw new IllegalArgumentException(
                    "Operation time cannot precede last session modification");
        }
    }

    private void validateState() {

        if (!expiresAt.isAfter(createdAt)) {

            throw new IllegalArgumentException(
                    "Session expiration must be after creation");
        }

        if (!refreshTokenExpiresAt.isAfter(createdAt)
                || refreshTokenExpiresAt.isAfter(expiresAt)) {

            throw new IllegalArgumentException(
                    "Invalid refresh token expiration");
        }

        if (lastRefreshedAt != null
                && (lastRefreshedAt.isBefore(createdAt)
                        || !lastRefreshedAt.isBefore(refreshTokenExpiresAt))) {

            throw new IllegalArgumentException(
                    "Invalid last refresh timestamp");
        }

        if (revokedAt == null) {

            if (revokedBy != null || revocationReason != null) {

                throw new IllegalArgumentException(
                        "Invalid session revocation state");
            }

        } else {

            var lastOperationAt = lastRefreshedAt == null
                    ? createdAt
                    : lastRefreshedAt;

            if (revokedAt.isBefore(lastOperationAt)
                    || !revokedAt.isBefore(refreshTokenExpiresAt)
                    || revocationReason == null) {

                throw new IllegalArgumentException(
                        "Invalid session revocation information");
            }
        }

        if (version < 1
                || originalVersion < 0
                || originalVersion > version) {

            throw new IllegalArgumentException(
                    "Invalid aggregate version");
        }
    }

    public static AuthenticationSession rehydrate(
            SessionId id,
            UserId userId,
            RefreshTokenHash refreshTokenHash,
            Instant createdAt,
            Instant expiresAt,
            Instant refreshTokenExpiresAt,
            Instant lastRefreshedAt,
            Instant revokedAt,
            UserId revokedBy,
            SessionRevocationReason revocationReason,
            long version) {

        return new AuthenticationSession(
                id,
                userId,
                refreshTokenHash,
                createdAt,
                expiresAt,
                refreshTokenExpiresAt,
                lastRefreshedAt,
                revokedAt,
                revokedBy,
                revocationReason,
                version,
                version);
    }

    public SessionId getId() {
        return id;
    }

    public UserId getUserId() {
        return userId;
    }

    public RefreshTokenHash getRefreshTokenHash() {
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

    public UserId getRevokedBy() {
        return revokedBy;
    }

    public SessionRevocationReason getRevocationReason() {
        return revocationReason;
    }

    public long getVersion() {
        return version;
    }

    public long getOriginalVersion() {
        return originalVersion;
    }
}