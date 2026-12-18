package com.northgate.insurance.platform.api.models.idempotency;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.transaction.annotation.Isolation;

/**
 * Metadata of one idempotent business command request.
 *
 * @param key                 validated client idempotency key
 * @param operation           protected operation; part of the key scope
 * @param actorId             authenticated actor taken from the validated
 *                            security context, never from the request; part
 *                            of the key scope
 * @param isolation           isolation the business command requires. The
 *                            executor starts the transaction with it, and the
 *                            command handler joins that transaction, so it
 *                            must equal the isolation declared by the
 *                            handler.
 * @param resourceIdentifiers business-relevant path parameters (for example
 *                            the quote or policy id); part of the fingerprint
 * @param payload             validated request body; part of the fingerprint.
 *                            May be {@code null} for commands without a body.
 * @param authorization       current authorization check. It runs inside the
 *                            transaction for new executions and before every
 *                            replay, so a user whose permission was revoked
 *                            never receives a stored response.
 */
public record IdempotencyRequest(
        IdempotencyKey key,
        IdempotencyOperation operation,
        UUID actorId,
        Isolation isolation,
        Map<String, Object> resourceIdentifiers,
        Object payload,
        Runnable authorization) {

    public IdempotencyRequest {

        Objects.requireNonNull(key, "Idempotency key is required");
        Objects.requireNonNull(operation, "Operation is required");
        Objects.requireNonNull(actorId, "Actor is required");
        Objects.requireNonNull(isolation, "Isolation is required");
        Objects.requireNonNull(authorization, "Authorization check is required");

        resourceIdentifiers = resourceIdentifiers == null
                ? Map.of()
                : Map.copyOf(resourceIdentifiers);
    }
}
