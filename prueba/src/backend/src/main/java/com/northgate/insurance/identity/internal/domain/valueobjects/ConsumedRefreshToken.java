package com.northgate.insurance.identity.internal.domain.valueobjects;

import java.time.Instant;
import java.util.Objects;

public record ConsumedRefreshToken(

        RefreshTokenHash tokenHash,

        SessionId sessionId,

        Instant consumedAt,

        Instant originalExpiresAt,

        long aggregateVersion

) {

    public ConsumedRefreshToken {

        Objects.requireNonNull(tokenHash);
        Objects.requireNonNull(sessionId);
        Objects.requireNonNull(consumedAt);
        Objects.requireNonNull(originalExpiresAt);

        if (!consumedAt.isBefore(originalExpiresAt)) {

            throw new IllegalArgumentException(
                    "Refresh token must be consumed before expiration");
        }

        if (aggregateVersion < 2) {

            throw new IllegalArgumentException(
                    "Invalid refresh token rotation version");
        }
    }

    @Override
    public String toString() {

        return "ConsumedRefreshToken[" +
                "tokenHash=[PROTECTED]" +
                ", sessionId=" + sessionId +
                ", consumedAt=" + consumedAt +
                ", originalExpiresAt=" + originalExpiresAt +
                ", aggregateVersion=" + aggregateVersion +
                "]";
    }
}