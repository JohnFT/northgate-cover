package com.northgate.insurance.identity.internal.application.commands.activateuser;

import java.time.Clock;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.services.SecurityTimestamps;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.domain.enums.SessionRevocationReason;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.user.security.UserStatusManagementInterface;

/**
 * Reactivates a user. Reactivation never restores a session: revoked sessions
 * are immutable, and any session still active (which can only predate the
 * deactivation) is revoked before the user becomes active again, so a new
 * login is always required.
 *
 * <p>
 * The target's user security lock is acquired before any state is read,
 * under READ_COMMITTED. The administrator protection lock is not needed:
 * activation can only increase the number of active administrators.
 */
public class ActivateUserCommandHandler {

    private final UserStatusManagementInterface userStatusManagement;
    private final AuthorizationServiceInterface authorizationService;
    private final UserSecurityLockInterface userSecurityLock;
    private final SessionRevocationService sessionRevocationService;
    private final Clock clock;

    public ActivateUserCommandHandler(
            UserStatusManagementInterface userStatusManagement,
            AuthorizationServiceInterface authorizationService,
            UserSecurityLockInterface userSecurityLock,
            SessionRevocationService sessionRevocationService,
            Clock clock) {

        this.userStatusManagement = Objects.requireNonNull(userStatusManagement);
        this.authorizationService = Objects.requireNonNull(authorizationService);
        this.userSecurityLock = Objects.requireNonNull(userSecurityLock);
        this.sessionRevocationService = Objects.requireNonNull(sessionRevocationService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void handle(
            ActivateUserCommand command,
            EventProcessingContext context) {

        Objects.requireNonNull(command, "Command is required");
        Objects.requireNonNull(context, "Event context is required");

        // 1. Lock before reading any state
        this.userSecurityLock.acquire(command.userId());

        // 2. Authorization against current state
        this.authorizationService.requirePermission(
                command.performedBy(),
                Permission.USER_ACTIVATE);

        var now = SecurityTimestamps.now(this.clock);

        // 3. Defense in depth: no pre-deactivation session may survive
        this.sessionRevocationService.revokeAllForSecurityEvent(
                command.userId(),
                command.performedBy(),
                SessionRevocationReason.USER_DEACTIVATED,
                now,
                context);

        // 4. Activate (rejects unknown or already active users)
        this.userStatusManagement.activate(
                command.userId(),
                command.performedBy(),
                command.reason(),
                now,
                context);
    }
}
