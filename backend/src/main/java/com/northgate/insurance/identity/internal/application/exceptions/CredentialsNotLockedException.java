package com.northgate.insurance.identity.internal.application.exceptions;

public class CredentialsNotLockedException
        extends RuntimeException {

    public CredentialsNotLockedException() {
        super("User credentials are not locked");
    }
}