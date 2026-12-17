package com.northgate.insurance.projection.internal.application.exceptions;

/**
 * The event's aggregate type, routing key, event type or schema version is
 * not part of the contracts this projection understands.
 */
public class UnsupportedIntegrationEventException extends ProjectionException {

    private static final long serialVersionUID = 1L;

    public UnsupportedIntegrationEventException(String message) {
        super(message);
    }

    @Override
    public boolean isRetryable() {
        return false;
    }
}
