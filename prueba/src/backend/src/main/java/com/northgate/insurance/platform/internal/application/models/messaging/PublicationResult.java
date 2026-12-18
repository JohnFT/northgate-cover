package com.northgate.insurance.platform.internal.application.models.messaging;

import java.util.Objects;

/**
 * Immutable result of one publication attempt.
 *
 * <p>
 * {@code detail} is a short, sanitized diagnostic for logs and for
 * {@code outbox_messages.last_error}: it never contains the payload,
 * credentials or connection URIs, and is bounded to
 * {@link #MAX_DETAIL_LENGTH} characters.
 */
public record PublicationResult(
        PublicationStatus status,
        String detail) {

    public static final int MAX_DETAIL_LENGTH = 500;

    public PublicationResult {
        Objects.requireNonNull(status, "Publication status is required");

        detail = sanitize(detail == null || detail.isBlank()
                ? status.name()
                : detail);
    }

    public static PublicationResult confirmed() {
        return new PublicationResult(PublicationStatus.CONFIRMED, "Broker acknowledged the message");
    }

    public static PublicationResult failure(PublicationStatus status, String detail) {
        if (status == PublicationStatus.CONFIRMED) {
            throw new IllegalArgumentException("A failure cannot be confirmed");
        }

        return new PublicationResult(status, detail);
    }

    public boolean isConfirmed() {
        return status == PublicationStatus.CONFIRMED;
    }

    public boolean isRetryable() {
        return status.isRetryable();
    }

    /** Error text persisted with the message: status plus detail. */
    public String errorDescription() {
        return sanitize(status.name() + ": " + detail);
    }

    private static String sanitize(String value) {
        String singleLine = value.replaceAll("[\\r\\n\\t]+", " ").strip();

        return singleLine.length() <= MAX_DETAIL_LENGTH
                ? singleLine
                : singleLine.substring(0, MAX_DETAIL_LENGTH - 3) + "...";
    }
}
