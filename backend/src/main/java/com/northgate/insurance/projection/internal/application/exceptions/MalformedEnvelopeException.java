package com.northgate.insurance.projection.internal.application.exceptions;

/**
 * The transport message is not a valid integration event envelope (bad JSON,
 * missing or mistyped fields, unsupported schema). Never retryable.
 */
public class MalformedEnvelopeException extends ProjectionException {

    private static final long serialVersionUID = 1L;

    public MalformedEnvelopeException(String message) {
        super(message);
    }

    public MalformedEnvelopeException(String message, Throwable cause) {
        super(message, cause);
    }

    @Override
    public boolean isRetryable() {
        return false;
    }
}
