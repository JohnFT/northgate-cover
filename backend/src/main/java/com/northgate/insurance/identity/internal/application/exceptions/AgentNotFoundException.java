package com.northgate.insurance.identity.internal.application.exceptions;

public class AgentNotFoundException extends RuntimeException {

    public AgentNotFoundException() {
        super("Agent not found");
    }
}