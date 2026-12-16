package com.northgate.insurance.identity.internal.application.exceptions;

public class LastAdministratorException
        extends RuntimeException {

    public LastAdministratorException() {
        super("The system must retain at least one active administrator");
    }
}