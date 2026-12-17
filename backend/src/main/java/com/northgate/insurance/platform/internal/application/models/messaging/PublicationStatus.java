package com.northgate.insurance.platform.internal.application.models.messaging;

/**
 * Outcome of one attempt to hand an integration event to the broker.
 *
 * <p>
 * Only {@link #CONFIRMED} means the broker took responsibility for the
 * message: it acknowledged it and did not return it as unroutable. A broker
 * confirmation does not mean any consumer processed it.
 */
public enum PublicationStatus {

    /** Broker ACK and not returned: published. */
    CONFIRMED(false, true),

    /** Broker NACK (internal broker error). Retryable. */
    REJECTED(true, false),

    /**
     * Returned by the broker: no queue matched the routing key with mandatory
     * publishing. A topology or configuration fault, retried a bounded number
     * of times so a corrected binding can still pick it up.
     */
    UNROUTABLE(true, false),

    /**
     * No confirmation within the timeout. Ambiguous: the broker may have
     * enqueued the message. Retried; consumers deduplicate by event id.
     */
    TIMEOUT(true, true),

    /** Connection or channel failure. Ambiguous when it happens after the send. */
    TRANSPORT_ERROR(true, true),

    /** The event cannot be encoded. Permanent: retrying cannot help. */
    SERIALIZATION_ERROR(false, false),

    /**
     * The publishing thread was interrupted while waiting (shutdown). The
     * outcome is unknown; the claim lease expires and the message is reclaimed.
     */
    INTERRUPTED(false, true);

    private final boolean retryable;

    private final boolean possiblyDelivered;

    PublicationStatus(boolean retryable, boolean possiblyDelivered) {
        this.retryable = retryable;
        this.possiblyDelivered = possiblyDelivered;
    }

    /** True when the publisher should schedule another attempt with backoff. */
    public boolean isRetryable() {
        return retryable;
    }

    /**
     * True when the broker may hold the message even though this attempt is
     * not reported as confirmed (duplicate delivery is possible).
     */
    public boolean isPossiblyDelivered() {
        return possiblyDelivered;
    }
}
