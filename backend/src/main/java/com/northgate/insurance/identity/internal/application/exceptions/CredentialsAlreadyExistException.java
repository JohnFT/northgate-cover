package com.northgate.insurance.identity.internal.application.exceptions;

public class CredentialsAlreadyExistException
        extends RuntimeException {

    public CredentialsAlreadyExistException() {
        super("User credentials already exist");
    }
}