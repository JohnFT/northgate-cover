package com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.application.exceptions.AdministratorBootstrapException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.security.UserProvisioningInterface;

/**
 * Provisions the initial administrator, attributed to {@code SYSTEM}.
 *
 * <p>
 * One READ_COMMITTED transaction:
 * <ol>
 * <li>Acquire the administrator protection lock. Concurrent bootstraps (for
 * example, several instances starting together) are serialized here, and every
 * read below happens after the lock, so it sees committed state.</li>
 * <li>If an active administrator exists, do nothing.</li>
 * <li>If administrator accounts exist but none is active, fail: an inactive
 * administrator must be reactivated deliberately, never replaced.</li>
 * <li>Validate the password against the password policy.</li>
 * <li>Create the user through {@code user::security}. A username or
 * identification number collision fails; existing users are never modified.</li>
 * <li>Acquire the new user's security lock (lock order: administrator
 * protection, then user).</li>
 * <li>Create credentials with the {@code ADMIN} role only.</li>
 * </ol>
 * User, credentials, roles, audit records and Outbox messages commit together
 * or not at all.
 */
public class BootstrapAdministratorCommandHandler {

    private final AdministratorProtectionService administratorProtection;
    private final UserProvisioningInterface userProvisioning;
    private final UserSecurityLockInterface userSecurityLock;
    private final UserCredentialsRepositoryInterface credentialsRepository;
    private final PasswordPolicyProviderInterface passwordPolicyProvider;
    private final PasswordEncoderInterface passwordEncoder;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Clock clock;

    public BootstrapAdministratorCommandHandler(
            AdministratorProtectionService administratorProtection,
            UserProvisioningInterface userProvisioning,
            UserSecurityLockInterface userSecurityLock,
            UserCredentialsRepositoryInterface credentialsRepository,
            PasswordPolicyProviderInterface passwordPolicyProvider,
            PasswordEncoderInterface passwordEncoder,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Clock clock) {

        this.administratorProtection = Objects.requireNonNull(administratorProtection);
        this.userProvisioning = Objects.requireNonNull(userProvisioning);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.credentialsRepository = Objects.requireNonNull(credentialsRepository);
        this.passwordPolicyProvider = Objects.requireNonNull(passwordPolicyProvider);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * @return the new administrator's id, or empty if an active administrator
     *         already existed and nothing was changed
     * @throws AdministratorBootstrapException if administrator accounts exist
     *         but none is active, or the configured identity is already in use
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<UserId> handle(
            BootstrapAdministratorCommand command,
            EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event processing context is required");

        administratorProtection.acquireLock();

        if (administratorProtection.activeAdministratorExists()) {
            return Optional.empty();
        }

        if (administratorProtection.administratorAccountExists()) {
            throw new AdministratorBootstrapException(
                    "Administrator bootstrap refused: administrator accounts exist "
                            + "but none is active. Reactivate an administrator instead.");
        }

        passwordPolicyProvider
                .getPolicy()
                .validate(command.rawPassword());

        Instant now = SecurityTimestamps.now(clock);

        UserId userId = provisionUser(command, now, context);

        userSecurityLock.acquire(userId);

        UserCredentials credentials = UserCredentials.createBySystem(
                userId,
                passwordEncoder.encode(command.rawPassword()),
                Set.of(Role.ADMIN),
                command.reason(),
                now);

        credentialsRepository.save(credentials);

        eventProcessor.process(
                credentials.pullDomainEvents(),
                context,
                auditMapper,
                integrationMapper);

        return Optional.of(userId);
    }

    private UserId provisionUser(
            BootstrapAdministratorCommand command,
            Instant now,
            EventProcessingContext context) {

        try {

            return userProvisioning.provisionBySystem(
                    command.username(),
                    command.email(),
                    command.firstName(),
                    command.lastName(),
                    command.idNumber(),
                    command.reason(),
                    now,
                    context);

        } catch (BusinessException exception) {

            if (exception.getCode() == ErrorCode.USER_ALREADY_EXISTS) {
                throw new AdministratorBootstrapException(
                        "Administrator bootstrap refused: the configured username or "
                                + "identification number belongs to an existing user. "
                                + "Existing users are never modified.");
            }

            throw exception;
        }
    }
}
