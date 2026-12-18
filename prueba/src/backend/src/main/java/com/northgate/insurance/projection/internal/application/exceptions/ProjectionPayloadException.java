package com.northgate.insurance.projection.internal.application.exceptions;

/** An event payload cannot be decoded into its contract. */
public class ProjectionPayloadException extends ProjectionException {

    private static final long serialVersionUID = 1L;

    public ProjectionPayloadException(String message, Throwable cause) {
        super(message, cause);
    }

    public ProjectionPayloadException(String message) {
        super(message);
    }

    @Override
    public boolean isRetryable() {
        return false;
    }
}
