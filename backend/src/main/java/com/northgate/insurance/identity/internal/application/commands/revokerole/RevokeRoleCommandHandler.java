package com.northgate.insurance.identity.internal.application.commands.revokerole;

import java.time.Clock;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.application.exceptions.AgentNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

public class RevokeRoleCommandHandler {

        private final UserServiceInterface agentService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final AdministratorProtectionService administratorProtection;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public RevokeRoleCommandHandler(
                        UserServiceInterface agentService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        AdministratorProtectionService administratorProtection,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.agentService = agentService;
                this.authorizationService = authorizationService;
                this.repository = repository;
                this.administratorProtection = administratorProtection;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional
        public void handle(
                        RevokeRoleCommand command,
                        EventProcessingContext context) {
                // 1. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.ROLE_REVOKE);

                // 2. Protect administrator invariant
                if (command.role() == Role.ADMIN) {
                        this.administratorProtection.acquireLock();

                        // Revalidate authorization after acquiring the lock
                        this.authorizationService.requirePermission(
                                        command.performedBy(),
                                        Permission.ROLE_REVOKE);
                }

                // 3. Retrieve target agent
                UserInformation user = this.agentService
                                .findById(command.userId())
                                .orElseThrow(AgentNotFoundException::new);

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
                                this.clock.instant());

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