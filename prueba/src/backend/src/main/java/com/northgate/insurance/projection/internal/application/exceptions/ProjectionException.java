package com.northgate.insurance.projection.internal.application.exceptions;

/**
 * Base class of projection failures. Any of them rolls back the whole
 * projection transaction, including the inbox record, so the event is not
 * marked as processed and its redelivery is processed again.
 */
public abstract class ProjectionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected ProjectionException(String message) {
        super(message);
    }

    protected ProjectionException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Whether redelivering the same event can succeed without operator
     * intervention. Integrity and contract violations cannot; the transport
     * should route them to a dead letter queue.
     */
    public abstract boolean isRetryable();
}
