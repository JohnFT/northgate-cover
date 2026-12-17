package com.northgate.insurance.identity.internal.application.services;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Revokes authentication sessions.
 *
 * <p>
 * <b>Lock order.</b> Every operation acquires the owner's user security lock,
 * then locks the affected session rows (mass revocation locks them ordered by
 * identifier), and only then reads the current time. The session owner is
 * resolved with a scalar query beforehand so that no session entity is cached
 * before its row is locked.
 *
 * <p>
 * <b>Atomicity.</b> Session updates and their audit records are written in the
 * same transaction. Revocation is permanent (the database rejects any update
 * of a revoked session) and idempotent: sessions that are already revoked or
 * expired are skipped and produce no event.
 */
public class SessionRevocationService {

    /** Reasons accepted for revoking every active session of a user. */
    private static final Set<SessionRevocationReason> MASS_REVOCATION_REASONS = EnumSet.of(
            SessionRevocationReason.PASSWORD_CHANGED,
            SessionRevocationReason.USER_DEACTIVATED,
            SessionRevocationReason.CREDENTIALS_LOCKED,
            SessionRevocationReason.ADMINISTRATIVE_REVOCATION);

    private final UserSecurityLockInterface userSecurityLock;
    private final AuthenticationSessionRepositoryInterface sessionRepository;
    private final AuthorizationServiceInterface authorizationService;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Clock clock;

    public SessionRevocationService(
            UserSecurityLockInterface userSecurityLock,
            AuthenticationSessionRepositoryInterface sessionRepository,
            AuthorizationServiceInterface authorizationService,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Clock clock) {

        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.authorizationService = Objects.requireNonNull(authorizationService);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Ends a session on behalf of its owner. The caller must pass the identity
     * established from a validated access token. A session that belongs to a
     * different user is reported as not found.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void logout(
            SessionId sessionId,
            UserId actor,
            EventProcessingContext context) {

        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(actor, "Actor is required");
        Objects.requireNonNull(context, "Event context is required");

        var owner = resolveOwner(sessionId);

        if (!owner.equals(actor)) {
            throw sessionNotFound();
        }

        revokeOne(
                owner,
                sessionId,
                actor,
                SessionRevocationReason.USER_LOGOUT,
                context);
    }

    /** Revokes any session; requires {@link Permission#SESSION_REVOKE}. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void revokeSession(
            SessionId sessionId,
            UserId actor,
            EventProcessingContext context) {

        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(actor, "Actor is required");
        Objects.requireNonNull(context, "Event context is required");

        authorizationService.requirePermission(
                actor,
                Permission.SESSION_REVOKE);

        revokeOne(
                resolveOwner(sessionId),
                sessionId,
                actor,
                SessionRevocationReason.ADMINISTRATIVE_REVOCATION,
                context);
    }

    /**
     * Revokes every active session of a user; requires
     * {@link Permission#SESSION_REVOKE}.
     *
     * @return the number of sessions revoked by this call
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int revokeAllSessions(
            UserId userId,
            UserId actor,
            EventProcessingContext context) {

        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(actor, "Actor is required");
        Objects.requireNonNull(context, "Event context is required");

        authorizationService.requirePermission(
                actor,
                Permission.SESSION_REVOKE);

        userSecurityLock.acquire(userId);

        return revokeAllLocked(
                userId,
                actor,
                SessionRevocationReason.ADMINISTRATIVE_REVOCATION,
                SecurityTimestamps.now(clock),
                context);
    }

    /**
     * Revokes every active session of a user as part of a security state
     * change (password change, credential lock, deactivation) performed by the
     * caller in the same transaction.
     *
     * <p>
     * The caller must already hold the user security lock, acquired before it
     * loaded any user, credential or session state, and must pass a timestamp
     * read after acquiring it. Acquiring the lock again here is a re-entrant
     * no-op that protects callers which have not.
     *
     * @param performedBy the responsible user, or {@code null} for
     *                    system-initiated revocation
     * @return the number of sessions revoked by this call
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int revokeAllForSecurityEvent(
            UserId userId,
            UserId performedBy,
            SessionRevocationReason reason,
            Instant now,
            EventProcessingContext context) {

        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(reason, "Revocation reason is required");
        Objects.requireNonNull(now, "Revocation time is required");
        Objects.requireNonNull(context, "Event context is required");

        if (!MASS_REVOCATION_REASONS.contains(reason)) {

            throw new IllegalArgumentException(
                    "Unsupported mass revocation reason: " + reason);
        }

        userSecurityLock.acquire(userId);

        return revokeAllLocked(userId, performedBy, reason, now, context);
    }

    /**
     * Revokes a session whose consumed refresh token was presented again.
     *
     * <p>
     * <b>Transaction boundary.</b> The revocation and its audit record must be
     * committed even though the request then fails. Call this method as its
     * own top-level transaction (or as the last step of a transaction that
     * then returns normally) and raise {@code REFRESH_TOKEN_REUSE_DETECTED}
     * only after it has committed. Throwing inside the same transaction would
     * roll the revocation back.
     *
     * @return {@code true} if this call revoked the session
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean revokeForRefreshTokenReuse(
            SessionId sessionId,
            EventProcessingContext context) {

        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(context, "Event context is required");

        var owner = sessionRepository.findUserIdBySessionId(sessionId);

        if (owner.isEmpty()) {
            return false;
        }

        return revokeOne(
                owner.get(),
                sessionId,
                null,
                SessionRevocationReason.REFRESH_TOKEN_REUSE,
                context);
    }

    private boolean revokeOne(
            UserId owner,
            SessionId sessionId,
            UserId performedBy,
            SessionRevocationReason reason,
            EventProcessingContext context) {

        // 1. User security lock, then session row lock
        userSecurityLock.acquire(owner);

        var session = sessionRepository
                .findByIdForUpdate(sessionId)
                .orElseThrow(SessionRevocationService::sessionNotFound);

        if (!session.getUserId().equals(owner)) {

            throw new IllegalStateException(
                    "Session owner changed while locked");
        }

        // 2. Timestamp after locks
        var now = SecurityTimestamps.now(clock);

        // 3. Revoke; already revoked or expired sessions produce no event
        if (!session.revoke(performedBy, reason, now)) {
            return false;
        }

        sessionRepository.save(session);

        eventProcessor.process(
                session.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);

        return true;
    }

    private int revokeAllLocked(
            UserId userId,
            UserId performedBy,
            SessionRevocationReason reason,
            Instant now,
            EventProcessingContext context) {

        var sessions = sessionRepository.findActiveByUserIdForUpdate(
                userId,
                now);

        var events = new ArrayList<DomainEventInterface>();

        var revoked = 0;

        for (AuthenticationSession session : sessions) {

            if (session.revoke(performedBy, reason, now)) {

                sessionRepository.save(session);

                events.addAll(session.pullDomainEvents());

                revoked++;
            }
        }

        eventProcessor.process(
                events,
                context,
                auditMapper,
                integrationMapper);

        return revoked;
    }

    private UserId resolveOwner(SessionId sessionId) {

        return sessionRepository
                .findUserIdBySessionId(sessionId)
                .orElseThrow(SessionRevocationService::sessionNotFound);
    }

    private static BusinessException sessionNotFound() {

        return new BusinessException(
                ErrorCode.SESSION_NOT_FOUND,
                "Authentication session not found");
    }
}
