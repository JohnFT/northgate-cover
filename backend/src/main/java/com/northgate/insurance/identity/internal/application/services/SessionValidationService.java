package com.northgate.insurance.identity.internal.application.services;

import java.time.Clock;
import java.util.Objects;

import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.models.ValidatedSession;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;

/**
 * Confirms that the session referenced by an access token is still usable.
 * Intended for the JWT authentication converter, after the token signature
 * and standard claims have been verified.
 *
 * <p>
 * Every check reads the write model, never projections, and the session is
 * never modified or renewed. Roles and permissions are not taken from the
 * token: callers resolve them through the authorization service. All
 * rejections are 401 errors, which the HTTP layer reports uniformly as
 * {@code AUTHENTICATION_FAILED}.
 */
public class SessionValidationService {

    private final AuthenticationSessionRepositoryInterface sessionRepository;
    private final UserServiceInterface userService;
    private final UserCredentialsRepositoryInterface credentialsRepository;
    private final Clock clock;

    public SessionValidationService(
            AuthenticationSessionRepositoryInterface sessionRepository,
            UserServiceInterface userService,
            UserCredentialsRepositoryInterface credentialsRepository,
            Clock clock) {

        this.sessionRepository = Objects.requireNonNull(sessionRepository);
        this.userService = Objects.requireNonNull(userService);
        this.credentialsRepository = Objects.requireNonNull(credentialsRepository);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * @param sessionId the {@code sid} claim of a verified access token
     * @param subject   the {@code sub} claim of the same token
     */
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public ValidatedSession validate(
            SessionId sessionId,
            UserId subject) {

        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(subject, "Subject is required");

        // 1. Resolve the session and bind it to the token subject
        var session = sessionRepository
                .findById(sessionId)
                .filter(candidate -> candidate.getUserId().equals(subject))
                .orElseThrow(() -> reject(
                        ErrorCode.SESSION_NOT_FOUND,
                        "Authentication session not found"));

        var now = SecurityTimestamps.now(clock);

        // A session created by an instance whose clock runs ahead cannot be
        // evaluated yet; reject rather than fail.
        if (now.isBefore(session.getCreatedAt())) {
            throw notActive();
        }

        // 2. Session state; expiration applies from the exact instant
        switch (session.getStatus(now)) {

            case ACTIVE -> {
                // Continue with the owner checks
            }

            case REVOKED -> throw reject(
                    ErrorCode.SESSION_REVOKED,
                    "Authentication session has been revoked");

            case EXPIRED -> throw reject(
                    ErrorCode.SESSION_EXPIRED,
                    "Authentication session has expired");
        }

        // 3. Owner must still be active
        var active = userService
                .findById(subject)
                .map(UserInformation::active)
                .orElse(false);

        if (!active) {
            throw notActive();
        }

        // 4. Credentials must exist, be unlocked and predate the session.
        // Password changes revoke every session; the timestamp comparison is a
        // second line of defense.
        var credentials = credentialsRepository
                .findById(subject)
                .orElseThrow(SessionValidationService::notActive);

        if (credentials.isLocked(now)
                || credentials.getPasswordChangedAt()
                        .isAfter(session.getCreatedAt())) {

            throw notActive();
        }

        return new ValidatedSession(
                subject,
                session.getId(),
                session.getEffectiveExpiresAt(),
                credentials.isPasswordChangeRequired());
    }

    private static BusinessException notActive() {

        return reject(
                ErrorCode.SESSION_NOT_ACTIVE,
                "Authentication session is not active");
    }

    private static BusinessException reject(
            ErrorCode code,
            String message) {

        return new BusinessException(code, message);
    }
}
