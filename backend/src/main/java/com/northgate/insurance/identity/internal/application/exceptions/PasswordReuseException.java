package com.northgate.insurance.identity.internal.application.exceptions;

public class PasswordReuseException
        extends RuntimeException {

    public PasswordReuseException() {
        super("New password must be different from the current password");
    }
}