package com.northgate.insurance.identity.internal.application.commands.createuser;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.security.UserProvisioningInterface;

/**
 * Creates a user, its credentials and its roles, attributed to the actor.
 *
 * <p>
 * <b>Initial password.</b> The user signs in the first time with their
 * identification number. It is stored as a temporary password, never as the
 * password: it skips the password policy (an identification number is
 * shorter), stops working after the configured TTL, and once used the user
 * must choose a password before doing anything else. The password itself is a
 * random secret nobody knows. Until then "forgot password" still works and
 * replaces the initial password.
 *
 * <p>
 * One READ_COMMITTED transaction: the actor needs {@code USER_CREATE},
 * {@code CREDENTIALS_CREATE} and {@code ROLE_ASSIGN}; user, credentials,
 * audit records and Outbox messages commit together or not at all. A
 * username, email or identification number in use fails with
 * {@code USER_ALREADY_EXISTS}, without saying which.
 */
public class CreateUserCommandHandler {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthorizationServiceInterface authorizationService;
    private final UserProvisioningInterface userProvisioning;
    private final UserSecurityLockInterface userSecurityLock;
    private final UserCredentialsRepositoryInterface credentialsRepository;
    private final PasswordEncoderInterface passwordEncoder;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Duration initialPasswordTtl;
    private final Clock clock;

    public CreateUserCommandHandler(
            AuthorizationServiceInterface authorizationService,
            UserProvisioningInterface userProvisioning,
            UserSecurityLockInterface userSecurityLock,
            UserCredentialsRepositoryInterface credentialsRepository,
            PasswordEncoderInterface passwordEncoder,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Duration initialPasswordTtl,
            Clock clock) {

        this.authorizationService = Objects.requireNonNull(authorizationService);
        this.userProvisioning = Objects.requireNonNull(userProvisioning);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.credentialsRepository = Objects.requireNonNull(credentialsRepository);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
        this.initialPasswordTtl = Objects.requireNonNull(initialPasswordTtl);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreatedUser handle(CreateUserCommand command, EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event processing context is required");

        // 1. Authorize: the user, its credentials and its roles
        authorizationService.requirePermission(command.performedBy(), Permission.USER_CREATE);
        authorizationService.requirePermission(command.performedBy(), Permission.CREDENTIALS_CREATE);
        authorizationService.requirePermission(command.performedBy(), Permission.ROLE_ASSIGN);

        if (command.roles().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "At least one role is required");
        }

        Instant now = SecurityTimestamps.now(clock);

        // 2. The user (uniqueness checked by the user module)
        UserId userId = userProvisioning.provision(
                command.username(),
                command.email(),
                command.firstName(),
                command.lastName(),
                command.idType(),
                command.idNumber(),
                command.performedBy(),
                command.reason(),
                now,
                context);

        userSecurityLock.acquire(userId);

        // 3. Credentials with a password nobody knows
        UserCredentials credentials = UserCredentials.create(
                userId,
                passwordEncoder.encode(randomSecret()),
                command.roles(),
                command.performedBy(),
                command.reason(),
                now);

        // 4. The identification number as initial (temporary) password
        Instant expiresAt = now.plus(initialPasswordTtl);

        credentials.issueTemporaryPassword(
                passwordEncoder.encode(command.idNumber().strip()),
                expiresAt,
                now);

        credentialsRepository.save(credentials);

        eventProcessor.process(
                credentials.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);

        return new CreatedUser(
                userId,
                command.username().strip(),
                command.email() == null ? null : command.email().strip().toLowerCase(Locale.ROOT),
                command.roles(),
                expiresAt);
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
