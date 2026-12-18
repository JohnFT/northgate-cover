package com.northgate.insurance.projection.internal.application.exceptions;

/**
 * The event stream contradicts the read model or the event contract: two
 * events for the same (version, sequence) slot, an impossible version
 * composition, or a read model row not at the expected version.
 */
public class ProjectionIntegrityException extends ProjectionException {

    private static final long serialVersionUID = 1L;

    public ProjectionIntegrityException(String message) {
        super(message);
    }

    @Override
    public boolean isRetryable() {
        return false;
    }
}
