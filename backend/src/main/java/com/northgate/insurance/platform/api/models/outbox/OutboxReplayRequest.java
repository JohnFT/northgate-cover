package com.northgate.insurance.platform.api.models.outbox;

import java.util.Objects;
import java.util.UUID;

/**
 * Manual replay of one FAILED outbox message.
 *
 * @param actorId authenticated administrator; authorization is checked by the
 *                caller before submitting the request
 * @param reason  mandatory operator justification, recorded in the audit log
 */
public record OutboxReplayRequest(
        UUID eventId,
        UUID actorId,
        String reason) {

    public static final int MAX_REASON_LENGTH = 500;

    public OutboxReplayRequest {
        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(actorId, "Actor is required");

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A replay reason is required");
        }

        reason = reason.strip();

        if (reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException(
                    "The replay reason must not exceed " + MAX_REASON_LENGTH + " characters");
        }
    }
}
