package com.northgate.insurance.identity.internal.application.commands.authenticate;

public record AuthenticationCommand(
        String username,
        String password) {

    public AuthenticationCommand {

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username is required");
        }

        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException(
                    "Password is required");
        }

        username = username.strip();
    }

    @Override
    public String toString() {
        return "AuthenticationCommand[PROTECTED]";
    }
}