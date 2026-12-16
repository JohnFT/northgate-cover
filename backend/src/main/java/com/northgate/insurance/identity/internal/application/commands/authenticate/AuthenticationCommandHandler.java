package com.northgate.insurance.identity.internal.application.commands.authenticate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.models.AuthenticationResult;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

public class AuthenticationCommandHandler {

    private final UserServiceInterface agentService;
    private final UserCredentialsRepositoryInterface repository;
    private final PasswordEncoderInterface passwordEncoder;
    private final AuthenticationPolicyProviderInterface policyProvider;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Clock clock;

    public AuthenticationCommandHandler(
            UserServiceInterface agentService,
            UserCredentialsRepositoryInterface repository,
            PasswordEncoderInterface passwordEncoder,
            AuthenticationPolicyProviderInterface policyProvider,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Clock clock) {
        this.agentService = agentService;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.policyProvider = policyProvider;
        this.eventProcessor = eventProcessor;
        this.auditMapper = auditMapper;
        this.integrationMapper = integrationMapper;
        this.clock = clock;
    }

    @Transactional
    public AuthenticationResult handle(
            AuthenticationCommand command,
            EventProcessingContext context) {

        // 1. Find agent
        Optional<UserInformation> agentResult = this.agentService.findByUsername(
                command.username());

        if (agentResult.isEmpty()) {
            return AuthenticationResult.failure();
        }

        UserInformation user = agentResult.get();

        // 2. Validate agent status
        if (!user.active()) {
            return AuthenticationResult.failure();
        }

        // 3. Retrieve credentials
        Optional<UserCredentials> credentialsResult = this.repository.findById(user.id());

        if (credentialsResult.isEmpty()) {
            return AuthenticationResult.failure();
        }

        UserCredentials credentials = credentialsResult.get();

        Instant now = this.clock.instant();

        // 4. Validate lock state
        if (credentials.isLocked(now)) {
            return AuthenticationResult.failure();
        }

        // 5. Verify password
        boolean passwordMatches = this.passwordEncoder.matches(
                command.password(),
                credentials.getPasswordHash());

        // 6. Handle failed authentication
        if (!passwordMatches) {

            credentials.registerFailedAttempt(
                    this.policyProvider.getPolicy(),
                    now);

            persistChanges(credentials, context);

            return AuthenticationResult.failure();
        }

        // 7. Handle successful authentication
        long previousVersion = credentials.getVersion();

        credentials.registerSuccessfulAuthentication(now);

        if (credentials.getVersion() != previousVersion) {
            persistChanges(credentials, context);
        }

        // 8. Return authenticated identity
        return AuthenticationResult.success(
                user.id(),
                credentials.getRoles(),
                credentials.getPermissions());
    }

    private void persistChanges(
            UserCredentials credentials,
            EventProcessingContext context) {
        this.repository.save(credentials);

        this.eventProcessor.process(
                credentials.pullDomainEvents(),
                context,
                this.auditMapper,
                this.integrationMapper);
    }
}