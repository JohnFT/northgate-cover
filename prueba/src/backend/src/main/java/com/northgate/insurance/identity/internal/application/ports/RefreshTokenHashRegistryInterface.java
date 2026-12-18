package com.northgate.insurance.identity.internal.application.ports;

import java.time.Instant;

import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

/**
 * Write-once registry of every refresh token hash ever issued. Reserving a
 * hash is the authoritative uniqueness check across current and consumed
 * refresh tokens, including under concurrency.
 */
public interface RefreshTokenHashRegistryInterface {

    /**
     * Reserves the hash within the current transaction.
     *
     * @return {@code true} if the hash was reserved, {@code false} if it was
     *         already registered
     */
    boolean reserve(
            RefreshTokenHash tokenHash,
            Instant reservedAt);
}
