package com.northgate.insurance.identity.internal.application.exceptions;

public class CredentialsAlreadyExistException
        extends RuntimeException {

    public CredentialsAlreadyExistException() {
        super("Agent credentials already exist");
    }
}