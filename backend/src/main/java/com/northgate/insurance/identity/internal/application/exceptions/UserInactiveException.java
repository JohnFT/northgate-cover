package com.northgate.insurance.identity.internal.application.exceptions;

public class UserInactiveException extends RuntimeException {

    public UserInactiveException() {
        super("User is inactive");
    }
}