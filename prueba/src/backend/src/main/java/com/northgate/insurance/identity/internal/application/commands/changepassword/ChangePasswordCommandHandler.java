package com.northgate.insurance.identity.internal.application.commands.changepassword;

import java.time.Clock;
import java.time.Instant;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.exceptions.CredentialsLockedException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.InvalidCurrentPasswordException;
import com.northgate.insurance.identity.internal.application.exceptions.PasswordReuseException;
import com.northgate.insurance.identity.internal.application.exceptions.UserInactiveException;
import com.northgate.insurance.identity.internal.application.exceptions.UserNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Changes a user's password and revokes every active session of that user in
 * the same transaction.
 *
 * <p>
 * The user security lock is acquired before any state is read, under
 * READ_COMMITTED isolation, so that a session created concurrently either
 * commits before this transaction reads the active sessions (and is revoked)
 * or observes the new password state after it (and is never created with the
 * old password).
 */
public class ChangePasswordCommandHandler {

        private final UserServiceInterface userService;
        private final UserCredentialsRepositoryInterface repository;
        private final PasswordEncoderInterface passwordEncoder;
        private final PasswordPolicyProviderInterface passwordPolicyProvider;
        private final UserSecurityLockInterface userSecurityLock;
        private final SessionRevocationService sessionRevocationService;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final AuthenticationSessionRepositoryInterface sessionRepository;
        private final Clock clock;

        public ChangePasswordCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface repository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        Clock clock) {
                this.userService = userService;
                this.repository = repository;
                this.passwordEncoder = passwordEncoder;
                this.passwordPolicyProvider = passwordPolicyProvider;
                this.userSecurityLock = userSecurityLock;
                this.sessionRevocationService = sessionRevocationService;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.sessionRepository = sessionRepository;
                this.clock = clock;
        }

        @Transactional(isolation = Isolation.READ_COMMITTED)
        public void handle(
                        ChangePasswordCommand command,
                        EventProcessingContext context) {

                // 0. Acquire the user security lock before reading any state
                this.userSecurityLock.acquire(command.userId());

                // 1. Validate user
                UserInformation user = this.userService
                                .findById(command.userId())
                                .orElseThrow(UserNotFoundException::new);

                if (!user.active()) {
                        throw new UserInactiveException();
                }

                // 2. Retrieve credentials
                UserCredentials credentials = this.repository
                                .findById(command.userId())
                                .orElseThrow(CredentialsNotFoundException::new);

                Instant now = SecurityTimestamps.now(this.clock);

                this.validateAuthenticatedSession(command, now);

                // 3. Validate credentials state
                if (credentials.isLocked(now)) {
                        throw new CredentialsLockedException();
                }

                // 4. Verify current password
                if (!this.passwordEncoder.matches(
                                command.currentPassword(),
                                credentials.getPasswordHash())) {
                        throw new InvalidCurrentPasswordException();
                }

                // 5. Validate new password policy
                this.passwordPolicyProvider
                                .getPolicy()
                                .validate(command.newPassword());

                // 6. Prevent current password reuse
                if (this.passwordEncoder.matches(
                                command.newPassword(),
                                credentials.getPasswordHash())) {
                        throw new PasswordReuseException();
                }

                // 7. Encode new password
                PasswordHash newPasswordHash = this.passwordEncoder
                                .encode(command.newPassword());

                // 8. Execute domain operation
                credentials.changePassword(
                                newPasswordHash,
                                command.userId(),
                                "User requested password change",
                                now);

                // 9. Persist aggregate
                this.repository.save(credentials);

                // 10. Process domain events
                this.eventProcessor.process(
                                credentials.pullDomainEvents(),
                                context,
                                this.auditMapper,
                                this.integrationMapper);

                // 11. Revoke every active session, including the caller's
                this.sessionRevocationService.revokeAllForSecurityEvent(
                                command.userId(),
                                command.userId(),
                                SessionRevocationReason.PASSWORD_CHANGED,
                                now,
                                context);
        }

        private void validateAuthenticatedSession(
                        ChangePasswordCommand command,
                        Instant now) {

                var session = this.sessionRepository
                                .findByIdForUpdate(command.sessionId())
                                .orElseThrow(this::authenticationFailed);

                if (!session.getUserId().equals(command.userId())
                                || !session.isActive(now)) {

                        throw authenticationFailed();
                }
        }

        private BusinessException authenticationFailed() {

                return new BusinessException(
                                ErrorCode.AUTHENTICATION_FAILED,
                                "Authentication failed");
        }
}