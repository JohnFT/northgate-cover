package com.northgate.insurance.platform.internal.application.exceptions;

/**
 * The claim of an idempotency scope failed because another transaction
 * committed a record for it that this transaction cannot see (stale
 * REPEATABLE_READ snapshot, or a concurrent cleanup). PostgreSQL has aborted
 * the transaction, so it must be rolled back and the whole idempotent
 * execution retried in a new transaction. Never reaches the HTTP layer: the
 * executor converts exhausted retries into {@code CONCURRENT_MODIFICATION}.
 */
public class IdempotencyClaimConflictException extends RuntimeException {

    public IdempotencyClaimConflictException(String message) {
        super(message);
    }

    public IdempotencyClaimConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
