package com.northgate.insurance.platform.internal.application.ports;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyRecord;
import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyScope;
import com.northgate.insurance.platform.internal.application.models.idempotency.RequestFingerprint;
import com.northgate.insurance.platform.internal.application.models.idempotency.StoredResponse;

/**
 * Persistence and database-native concurrency control of idempotency records.
 * Every method requires an active transaction.
 */
public interface IdempotencyRepositoryInterface {

    /**
     * Acquires the transaction-scoped lock of the scope, waiting at most the
     * configured lock timeout.
     *
     * @throws com.northgate.insurance.platform.internal.application.exceptions.IdempotencyLockUnavailableException
     *         on timeout or deadlock; the transaction is aborted
     */
    void acquireScopeLock(IdempotencyScope scope);

    /** Completed record of the scope, expired or not. */
    Optional<IdempotencyRecord> findCompleted(IdempotencyScope scope);

    /**
     * Inserts an in-progress claim for the scope. When {@code replaceExpired}
     * is set, an expired record of the scope is deleted first.
     *
     * @throws com.northgate.insurance.platform.internal.application.exceptions.IdempotencyClaimConflictException
     *         when a concurrently committed record makes the claim impossible
     *         or the transaction snapshot is stale; the transaction must be
     *         rolled back and retried from outside
     */
    void claim(
            UUID recordId,
            IdempotencyScope scope,
            RequestFingerprint fingerprint,
            Instant createdAt,
            Instant expiresAt,
            boolean replaceExpired,
            Instant now);

    /** Completes this transaction's claim with the successful response. */
    void complete(
            UUID recordId,
            StoredResponse response,
            Instant completedAt);

    /**
     * Deletes up to {@code batchSize} records with {@code expiresAt <= now},
     * skipping rows locked by other transactions.
     *
     * @return number of deleted records
     */
    int deleteExpired(Instant now, int batchSize);
}
