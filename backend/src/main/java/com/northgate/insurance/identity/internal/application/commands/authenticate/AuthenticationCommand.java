package com.northgate.insurance.identity.internal.application.commands.authenticate;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public record AuthenticationCommand(
        String username,
        String password) {

    public AuthenticationCommand {

        // Malformed login attempts are reported exactly like any other
        // rejected attempt so that no detail about the account leaks.
        if (username == null || username.isBlank()
                || password == null || password.isEmpty()) {

            throw new BusinessException(
                    ErrorCode.AUTHENTICATION_FAILED,
                    "Authentication failed");
        }

        username = username.strip();
    }

    @Override
    public String toString() {
        return "AuthenticationCommand[PROTECTED]";
    }
}