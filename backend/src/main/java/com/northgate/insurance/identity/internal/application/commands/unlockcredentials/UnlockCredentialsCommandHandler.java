package com.northgate.insurance.identity.internal.application.commands.unlockcredentials;

import java.time.Clock;
import java.time.Instant;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.AgentNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsNotLockedException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;

public class UnlockCredentialsCommandHandler {

        private final UserServiceInterface agentService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public UnlockCredentialsCommandHandler(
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
                        UnlockCredentialsCommand command,
                        EventProcessingContext context) {

                // 1. Validate actor authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.CREDENTIALS_UNLOCK);

                // 2. Validate target agent existence
                this.agentService
                                .findById(command.agentId())
                                .orElseThrow(AgentNotFoundException::new);

                // 3. Retrieve credentials
                UserCredentials credentials = this.repository
                                .findById(command.agentId())
                                .orElseThrow(CredentialsNotFoundException::new);

                Instant now = this.clock.instant();

                // 4. Validate lock state
                if (!credentials.isLocked(now)) {
                        throw new CredentialsNotLockedException();
                }

                // 5. Execute domain operation
                credentials.unlock(
                                command.performedBy(),
                                command.reason(),
                                now);

                // 6. Persist aggregate
                this.repository.save(credentials);

                // 7. Process domain events
                this.eventProcessor.process(
                                credentials.pullDomainEvents(),
                                context,
                                this.auditMapper,
                                this.integrationMapper);
        }
}