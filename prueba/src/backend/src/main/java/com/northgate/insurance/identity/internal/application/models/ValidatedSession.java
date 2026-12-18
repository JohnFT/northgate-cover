package com.northgate.insurance.identity.internal.application.models;

import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

/**
 * A session confirmed as active against the write model. It deliberately
 * carries no roles, permissions or token material; permissions are resolved
 * server-side by the authorization service.
 */
public record ValidatedSession(

        UserId userId,

        SessionId sessionId,

        Instant expiresAt,

        /** The owner signed in with a temporary password and must change it. */
        boolean passwordChangeRequired

) {

    public ValidatedSession {

        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(expiresAt, "Session expiration is required");
    }
}
