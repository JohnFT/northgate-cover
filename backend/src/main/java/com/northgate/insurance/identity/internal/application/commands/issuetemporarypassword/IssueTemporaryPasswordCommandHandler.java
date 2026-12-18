package com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Stores a temporary password for a user who forgot theirs and tells the
 * caller where to send it.
 *
 * <p>
 * <b>Caller.</b> Only the BFF calls this, authenticated with the service key:
 * it generates the password, and only it may learn the recipient's address.
 * The browser always gets the same answer from the BFF, whether or not a
 * password was issued, so accounts cannot be enumerated.
 *
 * <p>
 * <b>Nothing to send</b> ({@link Optional#empty()}) when the login matches no
 * user, the user is inactive, has no email address or no credentials, or a
 * temporary password was issued less than the reissue interval ago (so the
 * endpoint cannot be used to flood a mailbox).
 *
 * <p>
 * <b>Lock-out safety.</b> The current password is not touched: it keeps
 * working until the user signs in with the temporary one. See
 * {@code UserCredentials#issueTemporaryPassword}.
 */
public class IssueTemporaryPasswordCommandHandler {

    private final UserServiceInterface userService;
    private final UserCredentialsRepositoryInterface repository;
    private final PasswordEncoderInterface passwordEncoder;
    private final PasswordPolicyProviderInterface passwordPolicyProvider;
    private final UserSecurityLockInterface userSecurityLock;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Duration temporaryPasswordTtl;
    private final Duration reissueInterval;
    private final Clock clock;

    public IssueTemporaryPasswordCommandHandler(
            UserServiceInterface userService,
            UserCredentialsRepositoryInterface repository,
            PasswordEncoderInterface passwordEncoder,
            PasswordPolicyProviderInterface passwordPolicyProvider,
            UserSecurityLockInterface userSecurityLock,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Duration temporaryPasswordTtl,
            Duration reissueInterval,
            Clock clock) {

        this.userService = Objects.requireNonNull(userService);
        this.repository = Objects.requireNonNull(repository);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder);
        this.passwordPolicyProvider = Objects.requireNonNull(passwordPolicyProvider);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
        this.temporaryPasswordTtl = Objects.requireNonNull(temporaryPasswordTtl);
        this.reissueInterval = Objects.requireNonNull(reissueInterval);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * @return the recipient of the temporary password, or empty if nothing
     *         must be sent
     * @throws com.northgate.insurance.shared.exceptions.BusinessException
     *         {@code PASSWORD_POLICY_VIOLATION} if the generated password does
     *         not satisfy the policy (a BFF misconfiguration)
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<TemporaryPasswordRecipient> handle(
            IssueTemporaryPasswordCommand command,
            EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event context is required");

        // 0. The generated password must satisfy the policy, whoever it is for
        this.passwordPolicyProvider
                .getPolicy()
                .validate(command.temporaryPassword());

        // 1. Resolve the user; usernames and emails are immutable
        var resolved = this.userService.findByUsernameOrEmail(command.login());

        if (resolved.isEmpty()) {
            return Optional.empty();
        }

        var userId = resolved.get().id();

        // 2. Lock, then read the authoritative state
        this.userSecurityLock.acquire(userId);

        Optional<UserInformation> userResult = this.userService.findById(userId);

        if (userResult.isEmpty()
                || !userResult.get().active()
                || userResult.get().email() == null) {
            return Optional.empty();
        }

        var user = userResult.get();

        var credentialsResult = this.repository.findById(userId);

        if (credentialsResult.isEmpty()) {
            return Optional.empty();
        }

        var credentials = credentialsResult.get();
        Instant now = SecurityTimestamps.now(this.clock);

        // 3. Throttle: one temporary password per reissue interval. Only
        // emailed ones count: an initial password (the identification number,
        // set at user creation) lives longer than this TTL, so its computed
        // issue time is in the future, and replacing it sends the first email.
        if (credentials.hasValidTemporaryPassword(now)) {

            Instant issuedAt = credentials.getTemporaryPasswordExpiresAt()
                    .minus(this.temporaryPasswordTtl);

            if (!issuedAt.isAfter(now) && now.isBefore(issuedAt.plus(this.reissueInterval))) {
                return Optional.empty();
            }
        }

        // 4. Issue it
        Instant expiresAt = now.plus(this.temporaryPasswordTtl);

        credentials.issueTemporaryPassword(
                this.passwordEncoder.encode(command.temporaryPassword()),
                expiresAt,
                now);

        this.repository.save(credentials);

        this.eventProcessor.process(
                credentials.pullDomainEvents(),
                context,
                this.auditMapper,
                this.integrationMapper);

        return Optional.of(
                new TemporaryPasswordRecipient(
                        user.email(),
                        user.firstName(),
                        user.lastName(),
                        expiresAt));
    }
}
