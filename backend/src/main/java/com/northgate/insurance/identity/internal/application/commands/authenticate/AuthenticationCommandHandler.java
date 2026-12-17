package com.northgate.insurance.identity.internal.application.commands.authenticate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.models.AuthenticationResult;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Authenticates a user by username and password.
 *
 * <p>
 * <b>Failure contract.</b> Every rejected attempt (unknown username, inactive
 * user, missing credentials, locked credentials, wrong password) returns the
 * same {@link AuthenticationResult#failure()}. Failures are returned, never
 * thrown, so that the failed-attempt counter, lockout state, audit records and
 * Outbox messages written by this transaction are committed. The inbound
 * adapter translates a failure result into {@code AUTHENTICATION_FAILED}
 * (HTTP 401).
 *
 * <p>
 * <b>Requirements for the future HTTP adapter.</b>
 * <ul>
 * <li>Report {@code CONCURRENT_MODIFICATION} and optimistic-locking failures
 * raised by this use case as {@code AUTHENTICATION_FAILED}. Concurrent failed
 * attempts against an existing account can conflict on the credentials
 * version, which an unknown username never does; a 409 would therefore reveal
 * that the account exists.</li>
 * <li>Apply rate limiting per source and per username. This handler does not
 * throttle requests, and account lockout alone does not prevent password
 * spraying across many accounts or probing of unknown usernames.</li>
 * </ul>
 *
 * <p>
 * <b>Timing.</b> Rejections that occur before password verification check the
 * submitted password against a dummy hash produced once by the same encoder,
 * so that every path pays roughly one password-hash verification. This reduces
 * but does not eliminate timing side channels. Known remaining differences:
 * <ul>
 * <li>Unknown usernames perform one lookup; existing usernames also load the
 * credentials.</li>
 * <li>A wrong password for an active, unlocked account writes the updated
 * credentials, audit records and Outbox messages; other rejections write
 * nothing.</li>
 * <li>Argon2 reads its cost parameters from each stored hash. Hashes created
 * under older encoder settings verify at a different cost than the dummy
 * hash, which always uses the current settings.</li>
 * </ul>
 */
public class AuthenticationCommandHandler {

    private final UserServiceInterface userService;
    private final UserCredentialsRepositoryInterface repository;
    private final PasswordEncoderInterface passwordEncoder;
    private final AuthenticationPolicyProviderInterface policyProvider;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final Clock clock;

    /**
     * Hash of a random secret, verified on every rejection that happens before
     * the real password check so that response times do not reveal whether the
     * user exists, is inactive, has credentials or is locked.
     */
    private final PasswordHash timingEqualizationHash;

    public AuthenticationCommandHandler(
            UserServiceInterface userService,
            UserCredentialsRepositoryInterface repository,
            PasswordEncoderInterface passwordEncoder,
            AuthenticationPolicyProviderInterface policyProvider,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            Clock clock) {
        this.userService = userService;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.policyProvider = policyProvider;
        this.eventProcessor = eventProcessor;
        this.auditMapper = auditMapper;
        this.integrationMapper = integrationMapper;
        this.clock = clock;
        this.timingEqualizationHash = passwordEncoder.encode(
                UUID.randomUUID().toString());
    }

    @Transactional
    public AuthenticationResult handle(
            AuthenticationCommand command,
            EventProcessingContext context) {

        // 1. Find user
        Optional<UserInformation> userResult = this.userService.findByUsername(
                command.username());

        if (userResult.isEmpty()) {
            return rejectWithoutVerification(command);
        }

        UserInformation user = userResult.get();

        // 2. Validate user status
        if (!user.active()) {
            return rejectWithoutVerification(command);
        }

        // 3. Retrieve credentials
        Optional<UserCredentials> credentialsResult = this.repository.findById(user.id());

        if (credentialsResult.isEmpty()) {
            return rejectWithoutVerification(command);
        }

        UserCredentials credentials = credentialsResult.get();

        Instant now = this.clock.instant();

        // 4. Validate lock state
        if (credentials.isLocked(now)) {
            return rejectWithoutVerification(command);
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

    /**
     * Every rejected login yields the same failure result, which the inbound
     * adapter reports as AUTHENTICATION_FAILED. Failures are returned rather
     * than thrown so that failed-attempt tracking is committed.
     */
    private AuthenticationResult rejectWithoutVerification(
            AuthenticationCommand command) {

        this.passwordEncoder.matches(
                command.password(),
                this.timingEqualizationHash);

        return AuthenticationResult.failure();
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