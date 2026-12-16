package com.northgate.insurance.identity.internal.application.exceptions;

public class AuthorizationDeniedException
        extends RuntimeException {

    public AuthorizationDeniedException() {
        super("Access denied");
    }
}