package com.northgate.insurance.identity.internal.application.exceptions;

/**
 * The initial administrator could not be provisioned and startup must stop.
 *
 * <p>
 * Raised only at startup, never through an HTTP response. Messages name the
 * condition but never the configured username, identification number or
 * password.
 */
public class AdministratorBootstrapException extends IllegalStateException {

    public AdministratorBootstrapException(String message) {
        super(message);
    }

    public AdministratorBootstrapException(String message, Throwable cause) {
        super(message, cause);
    }
}
