package com.northgate.insurance.identity.internal.application.commands.assignrole;

import java.time.Clock;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.UserInactiveException;
import com.northgate.insurance.identity.internal.application.exceptions.UserNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Assigns a role to a user's credentials.
 *
 * <p>
 * The target's user security lock is acquired before any state is read,
 * under READ_COMMITTED, so role changes serialize with login, password
 * changes, credential locking and deactivation instead of racing on the
 * credentials version. Authorization is checked after the lock.
 */
public class AssignRoleCommandHandler {

        private final UserServiceInterface userService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final UserSecurityLockInterface userSecurityLock;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public AssignRoleCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        UserSecurityLockInterface userSecurityLock,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.userService = userService;
                this.authorizationService = authorizationService;
                this.repository = repository;
                this.userSecurityLock = userSecurityLock;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional(isolation = Isolation.READ_COMMITTED)
        public void handle(
                        AssignRoleCommand command,
                        EventProcessingContext context) {

                // 0. Acquire the user security lock before reading any state
                this.userSecurityLock.acquire(command.userId());

                // 1. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.ROLE_ASSIGN);

                // 2. Validate target user
                UserInformation user = this.userService
                                .findById(command.userId())
                                .orElseThrow(UserNotFoundException::new);

                if (!user.active()) {
                        throw new UserInactiveException();
                }

                // 3. Retrieve credentials aggregate
                UserCredentials credentials = this.repository
                                .findById(command.userId())
                                .orElseThrow(CredentialsNotFoundException::new);

                // 4. Execute domain operation
                credentials.assignRole(
                                command.role(),
                                command.performedBy(),
                                command.reason(),
                                SecurityTimestamps.now(this.clock));

                // 5. Persist aggregate
                this.repository.save(credentials);

                // 6. Process domain events
                this.eventProcessor.process(
                                credentials.pullDomainEvents(),
                                context,
                                this.auditMapper,
                                this.integrationMapper);
        }
}