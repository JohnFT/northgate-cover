package com.northgate.insurance.identity.internal.application.commands.unlockcredentials;

import java.time.Clock;
import java.time.Instant;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotLockedException;
import com.northgate.insurance.identity.internal.application.exceptions.UserNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;

/**
 * Unlocks credentials locked by failed authentication attempts.
 *
 * <p>
 * Sessions are revoked when credentials are locked. As a second line of
 * defense, any session still active is revoked again before the lock is
 * lifted, so that access tokens issued before the lock can never become valid
 * again. The user security lock is acquired before any state is read.
 */
public class UnlockCredentialsCommandHandler {

        private final UserServiceInterface userService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final UserSecurityLockInterface userSecurityLock;
        private final SessionRevocationService sessionRevocationService;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public UnlockCredentialsCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.userService = userService;
                this.authorizationService = authorizationService;
                this.repository = repository;
                this.userSecurityLock = userSecurityLock;
                this.sessionRevocationService = sessionRevocationService;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional(isolation = Isolation.READ_COMMITTED)
        public void handle(
                        UnlockCredentialsCommand command,
                        EventProcessingContext context) {

                // 1. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.CREDENTIALS_UNLOCK);

                // 2. Acquire the user security lock before reading target state
                this.userSecurityLock.acquire(command.userId());

                // 3. Validate target user existence
                this.userService
                                .findById(command.userId())
                                .orElseThrow(UserNotFoundException::new);

                // 4. Retrieve credentials
                UserCredentials credentials = this.repository
                                .findById(command.userId())
                                .orElseThrow(CredentialsNotFoundException::new);

                Instant now = SecurityTimestamps.now(this.clock);

                // 5. Validate lock state
                if (!credentials.isLocked(now)) {
                        throw new CredentialsNotLockedException();
                }

                // 6. Revoke any session that survived the lock
                this.sessionRevocationService.revokeAllForSecurityEvent(
                                command.userId(),
                                command.performedBy(),
                                SessionRevocationReason.CREDENTIALS_LOCKED,
                                now,
                                context);

                // 7. Execute domain operation
                credentials.unlock(
                                command.performedBy(),
                                command.reason(),
                                now);

                // 8. Persist aggregate
                this.repository.save(credentials);

                // 9. Process domain events
                this.eventProcessor.process(
                                credentials.pullDomainEvents(),
                                context,
                                this.auditMapper,
                                this.integrationMapper);
        }
}