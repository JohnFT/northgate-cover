package com.northgate.insurance.identity.internal.application.exceptions;

public class LastAdministratorException
        extends RuntimeException {

    public LastAdministratorException() {
        super("The last active administrator cannot be removed");
    }
}