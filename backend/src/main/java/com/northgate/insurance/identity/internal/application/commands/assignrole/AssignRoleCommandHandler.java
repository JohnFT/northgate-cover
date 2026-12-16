package com.northgate.insurance.identity.internal.application.commands.assignrole;

import java.time.Clock;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.AgentInactiveException;
import com.northgate.insurance.identity.internal.application.exceptions.AgentNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

public class AssignRoleCommandHandler {

        private final UserServiceInterface agentService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public AssignRoleCommandHandler(
                        UserServiceInterface agentService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.agentService = agentService;
                this.authorizationService = authorizationService;
                this.repository = repository;
                this.eventProcessor = eventProcessor;
                this.auditMapper = auditMapper;
                this.integrationMapper = integrationMapper;
                this.clock = clock;
        }

        @Transactional
        public void handle(
                        AssignRoleCommand command,
                        EventProcessingContext context) {

                // 1. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.ROLE_ASSIGN);

                // 2. Validate target user
                UserInformation agent = this.agentService
                                .findById(command.userId())
                                .orElseThrow(AgentNotFoundException::new);

                if (!agent.active()) {
                        throw new AgentInactiveException();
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
                                this.clock.instant());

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