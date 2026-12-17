package com.northgate.insurance.identity.internal.application.commands.revokerole;

import java.time.Clock;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.UserNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Revokes a role from a user's credentials.
 *
 * <p>
 * Lock order: administrator protection lock (ADMIN role only), then the
 * target's user security lock, both before any state is read, under
 * READ_COMMITTED. Authorization is checked after the locks so that it reads
 * current state even when actor and target are the same user. Optimistic
 * versioning of the credentials is preserved.
 */
public class RevokeRoleCommandHandler {

        private final UserServiceInterface userService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final UserSecurityLockInterface userSecurityLock;
        private final AdministratorProtectionService administratorProtection;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public RevokeRoleCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        UserSecurityLockInterface userSecurityLock,
                        AdministratorProtectionService administratorProtection,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.userService = userService;
                this.authorizationService = authorizationService;
                this.repository = repository;
                this.userSecurityLock = userSecurityLock;
                this.administratorProtection = administratorProtection;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional(isolation = Isolation.READ_COMMITTED)
        public void handle(
                        RevokeRoleCommand command,
                        EventProcessingContext context) {
                // 1. Acquire locks before reading any state
                if (command.role() == Role.ADMIN) {
                        this.administratorProtection.acquireLock();
                }

                this.userSecurityLock.acquire(command.userId());

                // 2. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.ROLE_REVOKE);

                // 3. Retrieve target user
                UserInformation user = this.userService
                                .findById(command.userId())
                                .orElseThrow(UserNotFoundException::new);

                // 4. Retrieve credentials
                UserCredentials credentials = this.repository
                                .findById(command.userId())
                                .orElseThrow(CredentialsNotFoundException::new);

                // 5. Protect the last active administrator
                if (command.role() == Role.ADMIN
                                && credentials.hasRole(Role.ADMIN)
                                && user.active()) {
                        this.administratorProtection
                                        .ensureAnotherAdministratorExists(
                                                        command.userId());
                }

                // 6. Execute domain operation
                credentials.revokeRole(
                                command.role(),
                                command.performedBy(),
                                command.reason(),
                                SecurityTimestamps.now(this.clock));

                // 7. Persist aggregate
                this.repository.save(credentials);

                // 8. Process domain events
                this.eventProcessor.process(
                                credentials.pullDomainEvents(),
                                context,
                                this.auditMapper,
                                this.integrationMapper);
        }
}