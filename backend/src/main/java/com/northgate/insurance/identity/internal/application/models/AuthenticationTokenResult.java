package com.northgate.insurance.identity.internal.application.models;

import java.time.Instant;
import java.util.Objects;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

/**
 * Result of a successful authentication: a new session and its tokens.
 *
 * <p>
 * Internal application model. Inbound adapters must map it explicitly (for
 * example, refresh token to an HTTP-only cookie and access token to the
 * response body) and must never serialize it directly. It carries no roles or
 * permissions: authorization is always resolved server-side.
 */
public record AuthenticationTokenResult(

        UserId userId,

        SessionId sessionId,

        AccessToken accessToken,

        RefreshToken refreshToken,

        Instant accessTokenExpiresAt,

        Instant refreshTokenExpiresAt,

        Instant sessionExpiresAt,

        /**
         * The user signed in with a temporary password and must change it;
         * until then every other endpoint answers PASSWORD_CHANGE_REQUIRED.
         */
        boolean passwordChangeRequired

) {

    public AuthenticationTokenResult {

        Objects.requireNonNull(userId, "User ID is required");
        Objects.requireNonNull(sessionId, "Session ID is required");
        Objects.requireNonNull(accessToken, "Access token is required");
        Objects.requireNonNull(refreshToken, "Refresh token is required");
        Objects.requireNonNull(
                accessTokenExpiresAt,
                "Access token expiration is required");
        Objects.requireNonNull(
                refreshTokenExpiresAt,
                "Refresh token expiration is required");
        Objects.requireNonNull(
                sessionExpiresAt,
                "Session expiration is required");

        if (!accessTokenExpiresAt.equals(accessToken.expiresAt())) {

            throw new IllegalArgumentException(
                    "Access token expiration mismatch");
        }

        if (refreshTokenExpiresAt.isAfter(sessionExpiresAt)) {

            throw new IllegalArgumentException(
                    "Refresh token cannot outlive the session");
        }

        if (accessTokenExpiresAt.isAfter(refreshTokenExpiresAt)) {

            throw new IllegalArgumentException(
                    "Access token cannot outlive the session");
        }
    }

    @Override
    public String toString() {
        return "AuthenticationTokenResult[userId=" + userId
                + ", sessionId=" + sessionId
                + ", accessToken=[PROTECTED]"
                + ", refreshToken=[PROTECTED]"
                + ", accessTokenExpiresAt=" + accessTokenExpiresAt
                + ", refreshTokenExpiresAt=" + refreshTokenExpiresAt
                + ", sessionExpiresAt=" + sessionExpiresAt
                + ", passwordChangeRequired=" + passwordChangeRequired
                + "]";
    }
}
