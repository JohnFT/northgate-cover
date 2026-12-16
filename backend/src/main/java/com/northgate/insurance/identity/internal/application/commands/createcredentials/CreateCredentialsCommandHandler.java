package com.northgate.insurance.identity.internal.application.commands.createcredentials;

import java.time.Clock;
import java.time.Instant;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.AgentInactiveException;
import com.northgate.insurance.identity.internal.application.exceptions.AgentNotFoundException;
import com.northgate.insurance.identity.internal.application.exceptions.CredentialsAlreadyExistException;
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

public class CreateCredentialsCommandHandler {

        private final UserServiceInterface agentService;
        private final AuthorizationServiceInterface authorizationService;
        private final UserCredentialsRepositoryInterface repository;
        private final PasswordEncoderInterface passwordEncoder;
        private final PasswordPolicyProviderInterface passwordPolicyProvider;
        private final EventProcessorInterface eventProcessor;
        private final IdentityAuditEventMapper auditMapper;
        private final IdentityIntegrationEventMapper integrationMapper;
        private final Clock clock;

        public CreateCredentialsCommandHandler(
                        UserServiceInterface agentService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface repository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                this.agentService = agentService;
                this.authorizationService = authorizationService;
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
                        CreateCredentialsCommand command,
                        EventProcessingContext context) {
                // 1. Validate authorization
                this.authorizationService.requirePermission(
                                command.performedBy(),
                                Permission.CREDENTIALS_CREATE);

                // 2. Validate target agent
                UserInformation user = this.agentService
                                .findById(command.userId())
                                .orElseThrow(AgentNotFoundException::new);

                if (!user.active()) {
                        throw new AgentInactiveException();
                }

                // 3. Validate credentials uniqueness
                if (this.repository.existsById(command.userId())) {
                        throw new CredentialsAlreadyExistException();
                }

                // 4. Validate role assignment authorization
                if (!command.roles().isEmpty()) {
                        this.authorizationService.requirePermission(
                                        command.performedBy(),
                                        Permission.ROLE_ASSIGN);
                }

                // 5. Validate password policy
                this.passwordPolicyProvider
                                .getPolicy()
                                .validate(command.rawPassword());

                // 6. Encode password
                PasswordHash passwordHash = this.passwordEncoder
                                .encode(command.rawPassword());

                Instant now = this.clock.instant();

                // 7. Create aggregate
                UserCredentials credentials = UserCredentials.create(
                                command.userId(),
                                passwordHash,
                                command.roles(),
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