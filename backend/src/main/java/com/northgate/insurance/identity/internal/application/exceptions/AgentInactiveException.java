package com.northgate.insurance.identity.internal.application.exceptions;

public class AgentInactiveException extends RuntimeException {

    public AgentInactiveException() {
        super("Agent is inactive");
    }
}