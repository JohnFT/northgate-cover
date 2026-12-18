package com.northgate.insurance.identity.internal.application.models;

import java.util.Objects;

import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

/**
 * A freshly generated refresh token and the SHA-256 hash reserved for it. Only
 * the hash may be persisted; the raw token is returned to the client once.
 */
public record GeneratedRefreshToken(

        RefreshToken token,

        RefreshTokenHash hash

) {

    public GeneratedRefreshToken {

        Objects.requireNonNull(token, "Refresh token is required");
        Objects.requireNonNull(hash, "Refresh token hash is required");
    }

    @Override
    public String toString() {
        return "GeneratedRefreshToken[token=[PROTECTED], hash=[PROTECTED]]";
    }
}
