package com.northgate.insurance.identity.internal.application.commands.authenticate;

import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;
import com.northgate.insurance.identity.internal.application.ports.AccessTokenGeneratorInterface;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.SessionPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenGenerationService;
import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Creates an authentication session for a user whose password has just been
 * verified.
 *
 * <p>
 * <b>No unverified entry point.</b> {@link #create} is package-private and is
 * called only by {@link AuthenticationCommandHandler}, inside the transaction
 * in which it verified the password while holding the user security lock. No
 * operation accepts a bare user identifier, so a session cannot be created for
 * a user who has not authenticated.
 *
 * <p>
 * <b>Atomicity.</b> The refresh token hash reservation, the session row and
 * the {@code SessionCreated} audit record are written in the caller's
 * transaction and commit or roll back together. The access token is signed
 * last; if signing fails, nothing is persisted.
 */
public class SessionCreationService {

    private final UserSecurityLockInterface userSecurityLock;
    private final RefreshTokenGenerationService refreshTokenGenerationService;
    private final AccessTokenGeneratorInterface accessTokenGenerator;
    private final SessionPolicyProviderInterface sessionPolicyProvider;
    private final AuthenticationSessionRepositoryInterface sessionRepository;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;

    public SessionCreationService(
            UserSecurityLockInterface userSecurityLock,
            RefreshTokenGenerationService refreshTokenGenerationService,
            AccessTokenGeneratorInterface accessTokenGenerator,
            SessionPolicyProviderInterface sessionPolicyProvider,
            AuthenticationSessionRepositoryInterface sessionRepository,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper) {

        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.refreshTokenGenerationService = Objects.requireNonNull(
                refreshTokenGenerationService);
        this.accessTokenGenerator = Objects.requireNonNull(accessTokenGenerator);
        this.sessionPolicyProvider = Objects.requireNonNull(sessionPolicyProvider);
        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
    }

    /**
     * @param user        the authoritative user state read under the lock
     * @param credentials the credentials whose password was just verified
     * @param now         the authentication time, read after the lock and
     *                    normalized to database precision
     */
    AuthenticationTokenResult create(
            UserInformation user,
            UserCredentials credentials,
            Instant now,
            EventProcessingContext context) {

        Objects.requireNonNull(user, "User is required");
        Objects.requireNonNull(credentials, "Credentials are required");
        Objects.requireNonNull(now, "Authentication time is required");
        Objects.requireNonNull(context, "Event context is required");

        var userId = user.id();

        // 1. Security lock (re-entrant: the handler already holds it)
        userSecurityLock.acquire(userId);

        // 2. Re-assert the state the handler verified under the lock
        if (!credentials.getUserId().equals(userId)
                || !user.active()
                || credentials.isLocked(now)) {

            throw new IllegalStateException(
                    "Session creation requires an active user with unlocked credentials");
        }

        // 3. Generate and reserve a globally unique refresh token
        var refreshToken = refreshTokenGenerationService.generate(now);

        // 4. Create the session with the domain factory
        var session = AuthenticationSession.create(
                userId,
                refreshToken.hash(),
                sessionPolicyProvider.getPolicy(),
                now);

        // 5. Persist the session and its audit record
        sessionRepository.save(session);

        eventProcessor.process(
                session.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);

        // 6. Sign the access token, capped at the effective session expiration
        var accessToken = accessTokenGenerator.generate(
                userId,
                session.getId().value(),
                session.getEffectiveExpiresAt());

        return new AuthenticationTokenResult(
                userId,
                session.getId(),
                accessToken,
                refreshToken.token(),
                accessToken.expiresAt(),
                session.getRefreshTokenExpiresAt(),
                session.getExpiresAt(),
                credentials.isPasswordChangeRequired());
    }
}
