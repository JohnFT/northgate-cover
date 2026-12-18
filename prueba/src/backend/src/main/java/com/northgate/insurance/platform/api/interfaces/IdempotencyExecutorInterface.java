package com.northgate.insurance.platform.api.interfaces;

import java.util.function.Supplier;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyRequest;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResponse;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResult;

/**
 * Runs a business command at most once per (actor, operation, idempotency
 * key) within the retention period (ADR 0002).
 *
 * <p>
 * The executor owns the transaction: it must be called outside any
 * transaction, and the business command, its audit records, its Outbox
 * messages and the idempotency record commit atomically before the result is
 * returned. A replay never invokes {@code command}.
 */
public interface IdempotencyExecutorInterface {

    /**
     * @param request idempotency metadata, including the current authorization
     *                check and the isolation the command requires
     * @param command business command; runs inside the executor's transaction
     *                and returns the successful response to store
     * @return the committed or replayed response
     * @throws com.northgate.insurance.shared.exceptions.BusinessException
     *         {@code IDEMPOTENCY_CONFLICT} when the key was already used for a
     *         different request, {@code SERVICE_UNAVAILABLE} when the key lock
     *         could not be acquired in time, {@code CONCURRENT_MODIFICATION}
     *         when bounded concurrency retries are exhausted, or any exception
     *         raised by the authorization check or the command
     */
    IdempotencyResult execute(
            IdempotencyRequest request,
            Supplier<IdempotencyResponse> command);
}
