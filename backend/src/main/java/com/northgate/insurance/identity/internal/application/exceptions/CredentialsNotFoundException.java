package com.northgate.insurance.identity.internal.application.exceptions;

public class CredentialsNotFoundException extends RuntimeException {

    public CredentialsNotFoundException() {
        super("Agent credentials not found");
    }

}
