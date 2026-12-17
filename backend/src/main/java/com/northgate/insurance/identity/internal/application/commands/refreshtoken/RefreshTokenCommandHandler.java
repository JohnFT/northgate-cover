package com.northgate.insurance.identity.internal.application.commands.refreshtoken;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;
import com.northgate.insurance.identity.internal.application.ports.AccessTokenGeneratorInterface;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHasherInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHistoryRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.SessionPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenGenerationService;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenSessionResolver;
import com.northgate.insurance.identity.internal.domain.aggregates.AuthenticationSession;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.valueobjects.ConsumedRefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;

public class RefreshTokenCommandHandler {

        private final RefreshTokenHasherInterface tokenHasher;

        private final RefreshTokenSessionResolver sessionResolver;

        private final UserSecurityLockInterface userSecurityLock;

        private final UserServiceInterface userService;

        private final UserCredentialsRepositoryInterface credentialsRepository;

        private final AuthenticationSessionRepositoryInterface sessionRepository;

        private final RefreshTokenHistoryRepositoryInterface historyRepository;

        private final RefreshTokenGenerationService refreshTokenGenerationService;

        private final SessionPolicyProviderInterface sessionPolicyProvider;

        private final AccessTokenGeneratorInterface accessTokenGenerator;

        private final EventProcessorInterface eventProcessor;

        private final IdentityAuditEventMapper auditEventMapper;

        private final IdentityIntegrationEventMapper integrationEventMapper;

        private final Clock clock;

        public RefreshTokenCommandHandler(
                        RefreshTokenHasherInterface tokenHasher,
                        RefreshTokenSessionResolver sessionResolver,
                        UserSecurityLockInterface userSecurityLock,
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        RefreshTokenHistoryRepositoryInterface historyRepository,
                        Clock clock,
                        RefreshTokenGenerationService refreshTokenGenerationService,
                        SessionPolicyProviderInterface sessionPolicyProvider,
                        AccessTokenGeneratorInterface accessTokenGenerator,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditEventMapper,
                        IdentityIntegrationEventMapper integrationEventMapper) {

                this.tokenHasher = tokenHasher;
                this.sessionResolver = sessionResolver;
                this.userSecurityLock = userSecurityLock;
                this.userService = userService;
                this.credentialsRepository = credentialsRepository;
                this.sessionRepository = sessionRepository;
                this.historyRepository = historyRepository;
                this.clock = clock;
                this.refreshTokenGenerationService = refreshTokenGenerationService;
                this.sessionPolicyProvider = sessionPolicyProvider;
                this.accessTokenGenerator = accessTokenGenerator;
                this.eventProcessor = eventProcessor;
                this.auditEventMapper = auditEventMapper;
                this.integrationEventMapper = integrationEventMapper;
        }

        @Transactional(isolation = Isolation.READ_COMMITTED)
        public RefreshTokenResult handle(
                        RefreshTokenCommand command,
                        EventProcessingContext context) {

                var presentedHash = tokenHasher.hash(
                                command.refreshToken());

                var reference = sessionResolver.resolve(presentedHash);

                if (reference.isEmpty()) {

                        return new RefreshTokenResult.InvalidToken();
                }

                var sessionReference = reference.get();

                userSecurityLock.acquire(sessionReference.userId());

                var user = userService.findById(
                                sessionReference.userId());

                if (user.isEmpty() || !user.get().active()) {

                        return new RefreshTokenResult.InvalidToken();
                }

                var credentials = credentialsRepository.findById(
                                sessionReference.userId());

                if (credentials.isEmpty()) {

                        return new RefreshTokenResult.InvalidToken();
                }

                var session = sessionRepository.findByIdForUpdate(
                                sessionReference.sessionId());

                if (session.isEmpty()) {

                        return new RefreshTokenResult.InvalidToken();
                }

                var authenticationSession = session.get();

                var now = clock.instant()
                                .truncatedTo(ChronoUnit.MICROS);

                if (credentials.get().isLocked(now)) {

                        return new RefreshTokenResult.InvalidToken();
                }

                if (!authenticationSession.getUserId()
                                .equals(sessionReference.userId())) {

                        throw new IllegalStateException(
                                        "Authentication session owner mismatch");
                }

                if (!authenticationSession.isActive(now)) {

                        return new RefreshTokenResult.InvalidToken();
                }

                if (!authenticationSession.getRefreshTokenHash()
                                .equals(presentedHash)) {

                        return handleTokenMismatch(
                                        authenticationSession,
                                        presentedHash,
                                        context,
                                        now);
                }

                return rotateToken(
                                authenticationSession,
                                presentedHash,
                                credentials.get().isPasswordChangeRequired(),
                                context,
                                now);
        }

        private RefreshTokenResult handleTokenMismatch(
                        AuthenticationSession session,
                        RefreshTokenHash presentedHash,
                        EventProcessingContext context,
                        Instant now) {

                var consumedToken = historyRepository.findByTokenHash(presentedHash);

                if (consumedToken.isEmpty()) {

                        return new RefreshTokenResult.InvalidToken();
                }

                if (!consumedToken.get().sessionId()
                                .equals(session.getId())) {

                        return new RefreshTokenResult.InvalidToken();
                }

                session.revoke(
                                null,
                                SessionRevocationReason.REFRESH_TOKEN_REUSE,
                                now);

                sessionRepository.save(session);

                eventProcessor.process(
                                session.pullDomainEvents(),
                                context,
                                auditEventMapper,
                                integrationEventMapper);

                return new RefreshTokenResult.ReuseDetected();
        }

        private RefreshTokenResult rotateToken(
                        AuthenticationSession session,
                        RefreshTokenHash presentedHash,
                        boolean passwordChangeRequired,
                        EventProcessingContext context,
                        Instant now) {

                var previousHash = session.getRefreshTokenHash();

                var previousExpiresAt = session.getRefreshTokenExpiresAt();

                var generatedToken = refreshTokenGenerationService.generate(now);

                var sessionPolicy = sessionPolicyProvider.getPolicy();

                session.rotateRefreshToken(
                                presentedHash,
                                generatedToken.hash(),
                                sessionPolicy,
                                now);

                var consumedToken = new ConsumedRefreshToken(
                                previousHash,
                                session.getId(),
                                now,
                                previousExpiresAt,
                                session.getVersion());

                historyRepository.append(consumedToken);

                sessionRepository.save(session);

                var accessToken = accessTokenGenerator.generate(
                                session.getUserId(),
                                session.getId().value(),
                                session.getRefreshTokenExpiresAt());

                eventProcessor.process(
                                session.pullDomainEvents(),
                                context,
                                auditEventMapper,
                                integrationEventMapper);

                var result = new AuthenticationTokenResult(
                                session.getUserId(),
                                session.getId(),
                                accessToken,
                                generatedToken.token(),
                                accessToken.expiresAt(),
                                session.getRefreshTokenExpiresAt(),
                                session.getExpiresAt(),
                                passwordChangeRequired);

                return new RefreshTokenResult.Success(result);
        }
}