package com.northgate.insurance.identity.internal.application.commands.authenticate;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.northgate.insurance.identity.internal.application.exceptions.SecurityLockUnavailableException;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Authenticates a user by username or email and password and, on success,
 * creates an authentication session.
 *
 * <p>
 * <b>Temporary password.</b> When the password does not match and the user has
 * an unexpired temporary password (issued for a forgotten password), the
 * submitted password is checked against it too. A match makes it the password,
 * requires the user to change it and revokes every other session, in the same
 * transaction. The current password keeps working until then, so whoever
 * requests a reset cannot lock the owner out. This second check costs one more
 * hash verification only for users with a pending temporary password.
 *
 * <p>
 * <b>Transaction boundary.</b> The username is first resolved to a user
 * identifier without a transaction. Everything else runs in one READ_COMMITTED
 * transaction that acquires the user security lock before it reads any user,
 * credential or session state, then re-reads that state, takes the current
 * time, verifies the password, records the attempt and, on success, creates
 * the session. Password verification and session creation therefore cannot be
 * separated by a concurrent password change, credential lock or deactivation.
 * Because the persistence context is bound to that transaction, this handler
 * must not be invoked inside an existing transaction: entities loaded earlier
 * could be stale after the lock is granted.
 *
 * <p>
 * <b>Failure contract.</b> Every rejected attempt (unknown username, inactive
 * user, missing credentials, locked credentials, wrong password) returns
 * {@link Optional#empty()}. Failures are returned, never thrown, so that the
 * failed-attempt counter, lockout state, session revocations, audit records
 * and Outbox messages written by the transaction are committed. The inbound
 * adapter translates an empty result into {@code AUTHENTICATION_FAILED} (HTTP
 * 401). Token generation failures are thrown as internal errors and roll back
 * the whole transaction, including the new session.
 *
 * <p>
 * <b>Credential lock.</b> When a failed attempt locks the credentials, every
 * active session of the user is revoked in the same transaction, so access
 * tokens issued before the lock cannot become valid again once it is lifted.
 *
 * <p>
 * <b>Lock timeout.</b> If the user security lock cannot be acquired within the
 * configured timeout, the transaction is rolled back (no attempt is recorded)
 * and the attempt is reported as an ordinary failure. Unknown usernames never
 * take the lock, so a distinct error would reveal that the account exists.
 * This is the only error folded into the failure result: every other
 * exception, including infrastructure failures, propagates unchanged.
 *
 * <p>
 * <b>Concurrency.</b> Every operation that updates credentials (login, password
 * change, unlock, role assignment and revocation, deactivation) holds the user
 * security lock, so concurrent security mutations no longer surface as
 * optimistic-locking conflicts here. The HTTP adapter must therefore map only
 * an empty result to {@code AUTHENTICATION_FAILED} and leave other errors to
 * the global handler.
 *
 * <p>
 * <b>Requirement for the future HTTP adapter.</b> Apply rate limiting per
 * source and per username. This handler does not throttle requests, and
 * account lockout alone does not prevent password spraying across many
 * accounts or probing of unknown usernames.
 *
 * <p>
 * <b>Timing.</b> Rejections that occur before password verification check the
 * submitted password against a dummy hash produced once by the same encoder,
 * so that every path pays roughly one password-hash verification. This reduces
 * but does not eliminate timing side channels. Known remaining differences:
 * <ul>
 * <li>Unknown usernames perform one lookup and open no transaction; existing
 * usernames open a transaction, acquire the user security lock (and may wait
 * for it) and load the user and the credentials.</li>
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
    private final UserSecurityLockInterface userSecurityLock;
    private final SessionCreationService sessionCreationService;
    private final SessionRevocationService sessionRevocationService;
    private final EventProcessorInterface eventProcessor;
    private final IdentityAuditEventMapper auditMapper;
    private final IdentityIntegrationEventMapper integrationMapper;
    private final TransactionOperations readCommittedTransaction;
    private final Clock clock;

    /**
     * Hash of a random secret, verified on every rejection that happens before
     * the real password check so that response times do not reveal whether the
     * user exists, is inactive, has credentials or is locked.
     */
    private final PasswordHash timingEqualizationHash;

    /**
     * @param readCommittedTransaction transaction template configured with
     *                                 REQUIRED propagation and READ_COMMITTED
     *                                 isolation
     */
    public AuthenticationCommandHandler(
            UserServiceInterface userService,
            UserCredentialsRepositoryInterface repository,
            PasswordEncoderInterface passwordEncoder,
            AuthenticationPolicyProviderInterface policyProvider,
            UserSecurityLockInterface userSecurityLock,
            SessionCreationService sessionCreationService,
            SessionRevocationService sessionRevocationService,
            EventProcessorInterface eventProcessor,
            IdentityAuditEventMapper auditMapper,
            IdentityIntegrationEventMapper integrationMapper,
            TransactionOperations readCommittedTransaction,
            Clock clock) {
        this.userService = Objects.requireNonNull(userService);
        this.repository = Objects.requireNonNull(repository);
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder);
        this.policyProvider = Objects.requireNonNull(policyProvider);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.sessionCreationService = Objects.requireNonNull(sessionCreationService);
        this.sessionRevocationService = Objects.requireNonNull(sessionRevocationService);
        this.eventProcessor = Objects.requireNonNull(eventProcessor);
        this.auditMapper = Objects.requireNonNull(auditMapper);
        this.integrationMapper = Objects.requireNonNull(integrationMapper);
        this.readCommittedTransaction = Objects.requireNonNull(readCommittedTransaction);
        this.clock = Objects.requireNonNull(clock);
        this.timingEqualizationHash = passwordEncoder.encode(
                UUID.randomUUID().toString());
    }

    /**
     * @return the new session's tokens, or empty if authentication failed for
     *         any reason
     */
    public Optional<AuthenticationTokenResult> handle(
            AuthenticationCommand command,
            EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event context is required");

        if (TransactionSynchronizationManager.isActualTransactionActive()) {

            throw new IllegalStateException(
                    "Authentication must not run inside an existing transaction");
        }

        // 1. Resolve the username or email; identifiers, usernames and
        // emails are immutable, so this lookup needs neither the lock nor a
        // transaction
        Optional<UserId> userId = this.userService
                .findByUsernameOrEmail(command.username())
                .map(UserInformation::id);

        if (userId.isEmpty()) {
            return rejectWithoutVerification(command);
        }

        // 2. Lock, revalidate, verify and create the session atomically
        try {

            return this.readCommittedTransaction.execute(
                    status -> authenticate(userId.get(), command, context));

        } catch (SecurityLockUnavailableException exception) {

            // Rolled back; reported like any other failed attempt
            return Optional.empty();
        }
    }

    private Optional<AuthenticationTokenResult> authenticate(
            UserId userId,
            AuthenticationCommand command,
            EventProcessingContext context) {

        // 1. Acquire the user security lock before reading any state
        this.userSecurityLock.acquire(userId);

        // 2. Revalidate the user
        Optional<UserInformation> userResult = this.userService.findById(userId);

        if (userResult.isEmpty() || !userResult.get().active()) {
            return rejectWithoutVerification(command);
        }

        UserInformation user = userResult.get();

        // 3. Retrieve credentials
        Optional<UserCredentials> credentialsResult = this.repository.findById(userId);

        if (credentialsResult.isEmpty()) {
            return rejectWithoutVerification(command);
        }

        UserCredentials credentials = credentialsResult.get();

        // 4. Current time, read after the lock
        var now = SecurityTimestamps.now(this.clock);

        // 5. Validate lock state
        if (credentials.isLocked(now)) {
            return rejectWithoutVerification(command);
        }

        // 6. Verify password
        boolean passwordMatches = this.passwordEncoder.matches(
                command.password(),
                credentials.getPasswordHash());

        boolean temporaryPasswordMatches = !passwordMatches
                && credentials.hasValidTemporaryPassword(now)
                && this.passwordEncoder.matches(
                        command.password(),
                        credentials.getTemporaryPasswordHash());

        // 7. Handle failed authentication
        if (!passwordMatches && !temporaryPasswordMatches) {

            credentials.registerFailedAttempt(
                    this.policyProvider.getPolicy(),
                    now);

            persistChanges(credentials, context);

            if (credentials.isLocked(now)) {

                this.sessionRevocationService.revokeAllForSecurityEvent(
                        userId,
                        null,
                        SessionRevocationReason.CREDENTIALS_LOCKED,
                        now,
                        context);
            }

            return Optional.empty();
        }

        // 8. Handle successful authentication
        long previousVersion = credentials.getVersion();

        if (temporaryPasswordMatches) {
            credentials.activateTemporaryPassword(now);
        }

        credentials.registerSuccessfulAuthentication(now);

        if (credentials.getVersion() != previousVersion) {
            persistChanges(credentials, context);
        }

        // The password changed: sessions opened with the previous one end
        if (temporaryPasswordMatches) {

            this.sessionRevocationService.revokeAllForSecurityEvent(
                    userId,
                    userId,
                    SessionRevocationReason.PASSWORD_CHANGED,
                    now,
                    context);
        }

        // 9. Create the session and its tokens
        return Optional.of(
                this.sessionCreationService.create(
                        user,
                        credentials,
                        now,
                        context));
    }

    /**
     * Every rejected login yields the same empty result, which the inbound
     * adapter reports as AUTHENTICATION_FAILED. Failures are returned rather
     * than thrown so that failed-attempt tracking is committed.
     */
    private Optional<AuthenticationTokenResult> rejectWithoutVerification(
            AuthenticationCommand command) {

        this.passwordEncoder.matches(
                command.password(),
                this.timingEqualizationHash);

        return Optional.empty();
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
