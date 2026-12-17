package com.northgate.insurance.platform.internal.application.models.idempotency;

import java.util.Objects;
import java.util.UUID;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyKey;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;

/** Uniqueness scope of an idempotency key: actor, operation and key. */
public record IdempotencyScope(
        UUID actorId,
        IdempotencyOperation operation,
        IdempotencyKey key) {

    public IdempotencyScope {

        Objects.requireNonNull(actorId, "Actor is required");
        Objects.requireNonNull(operation, "Operation is required");
        Objects.requireNonNull(key, "Idempotency key is required");
    }
}
