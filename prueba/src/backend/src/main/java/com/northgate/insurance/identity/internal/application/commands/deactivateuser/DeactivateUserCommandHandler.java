package com.northgate.insurance.identity.internal.application.commands.deactivateuser;

import java.time.Clock;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.application.exceptions.UserNotFoundException;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.security.UserStatusManagementInterface;

/**
 * Deactivates a user and permanently revokes every active session.
 *
 * <p>
 * <b>Lock order.</b> Administrator protection lock, then the target's user
 * security lock, both before any state is read, under READ_COMMITTED. The
 * administrator lock is taken unconditionally because whether the target is an
 * administrator can only be read reliably after it. Login never takes the
 * administrator lock, and no operation takes it after a user security lock,
 * so the order cannot invert.
 *
 * <p>
 * <b>Atomicity.</b> The status change, its audit record and Outbox message,
 * the session revocations and their audit records commit in one transaction. A
 * login waiting for the user security lock resumes after the commit, reads the
 * user as inactive and is rejected; a login that committed first has its
 * session revoked here.
 *
 * <p>
 * Authorization ({@code USER_DEACTIVATE}) is checked after the locks so that
 * it reads current state, including when actors deactivate themselves.
 */
public class DeactivateUserCommandHandler {

    private final UserServiceInterface userService;
    private final UserStatusManagementInterface userStatusManagement;
    private final AuthorizationServiceInterface authorizationService;
    private final UserCredentialsRepositoryInterface credentialsRepository;
    private final AdministratorProtectionService administratorProtection;
    private final UserSecurityLockInterface userSecurityLock;
    private final SessionRevocationService sessionRevocationService;
    private final Clock clock;

    public DeactivateUserCommandHandler(
            UserServiceInterface userService,
            UserStatusManagementInterface userStatusManagement,
            AuthorizationServiceInterface authorizationService,
            UserCredentialsRepositoryInterface credentialsRepository,
            AdministratorProtectionService administratorProtection,
            UserSecurityLockInterface userSecurityLock,
            SessionRevocationService sessionRevocationService,
            Clock clock) {

        this.userService = Objects.requireNonNull(userService);
        this.userStatusManagement = Objects.requireNonNull(userStatusManagement);
        this.authorizationService = Objects.requireNonNull(authorizationService);
        this.credentialsRepository = Objects.requireNonNull(credentialsRepository);
        this.administratorProtection = Objects.requireNonNull(administratorProtection);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.sessionRevocationService = Objects.requireNonNull(sessionRevocationService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void handle(
            DeactivateUserCommand command,
            EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event context is required");

        // 1. Locks, in the global order
        this.administratorProtection.acquireLock();
        this.userSecurityLock.acquire(command.userId());

        // 2. Authorization against current state
        this.authorizationService.requirePermission(
                command.performedBy(),
                Permission.USER_DEACTIVATE);

        // 3. Target state
        var user = this.userService
                .findById(command.userId())
                .orElseThrow(UserNotFoundException::new);

        // 4. Last active administrator protection
        var isActiveAdministrator = user.active()
                && this.credentialsRepository
                        .findById(command.userId())
                        .map(credentials -> credentials.hasRole(Role.ADMIN))
                        .orElse(false);

        if (isActiveAdministrator) {
            this.administratorProtection
                    .ensureAnotherAdministratorExists(command.userId());
        }

        var now = SecurityTimestamps.now(this.clock);

        // 5. Deactivate (rejects users that are already inactive)
        this.userStatusManagement.deactivate(
                command.userId(),
                command.performedBy(),
                command.reason(),
                now,
                context);

        // 6. Permanently revoke every active session
        this.sessionRevocationService.revokeAllForSecurityEvent(
                command.userId(),
                command.performedBy(),
                SessionRevocationReason.USER_DEACTIVATED,
                now,
                context);
    }
}
