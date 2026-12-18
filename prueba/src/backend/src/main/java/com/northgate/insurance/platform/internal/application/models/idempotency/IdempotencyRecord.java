package com.northgate.insurance.platform.internal.application.models.idempotency;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Completed idempotency record. In-progress claims exist only inside the
 * transaction that created them and are never loaded.
 *
 * <p>
 * A record protects its scope while {@code now < expiresAt}; from
 * {@code expiresAt} on it is treated as absent and may be removed.
 */
public record IdempotencyRecord(
        UUID recordId,
        IdempotencyScope scope,
        RequestFingerprint fingerprint,
        StoredResponse response,
        Instant createdAt,
        Instant expiresAt) {

    public IdempotencyRecord {

        Objects.requireNonNull(recordId, "Record id is required");
        Objects.requireNonNull(scope, "Scope is required");
        Objects.requireNonNull(fingerprint, "Fingerprint is required");
        Objects.requireNonNull(response, "Stored response is required");
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(expiresAt, "Expiration time is required");
    }

    public boolean isExpiredAt(Instant now) {

        return !now.isBefore(expiresAt);
    }

    public boolean matches(RequestFingerprint other) {

        return fingerprint.equals(other);
    }
}
