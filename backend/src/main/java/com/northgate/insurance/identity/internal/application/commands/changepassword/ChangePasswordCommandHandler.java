package com.northgate.insurance.identity.internal.application.commands.changepassword;

import java.time.Clock;
import java.time.Instant;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.exceptions.AgentInactiveException;
import com.northgate.insurance.identity.internal.application.exceptions.AgentNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.AuthorizationDeniedException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.InvalidCurrentPasswordException;
import com.northgate.insurance.identity.internal.application.exceptions.PasswordReuseException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

public class ChangePasswordCommandHandler {

        private final UserServiceInterface userService;
        private final UserCredentialsRepositoryInterface repository;
        private final PasswordEncoderInterface passwordEncoder;
        private final PasswordPolicyProviderInterface passwordPolicyProvider;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public ChangePasswordCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface repository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.userService = userService;
                this.repository = repository;
                this.passwordEncoder = passwordEncoder;
                this.passwordPolicyProvider = passwordPolicyProvider;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional
        public void handle(
                        ChangePasswordCommand command,
                        EventProcessingContext context) {

                // 1. Validate agent
                UserInformation user = this.userService
                                .findById(command.userId())
                                .orElseThrow(AgentNotFoundException::new);

                if (!user.active()) {
                        throw new AgentInactiveException();
                }

                // 2. Retrieve credentials
                UserCredentials credentials = this.repository
                                .findById(command.userId())
                                .orElseThrow(CredentialsNotFoundException::new);

                Instant now = this.clock.instant();

                // 3. Validate credentials state
                if (credentials.isLocked(now)) {
                        throw new AuthorizationDeniedException();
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
        }
}