package com.northgate.insurance.identity.internal.application.commands.logout;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;

public record LogoutCommand(

        RefreshToken refreshToken

) {

    public LogoutCommand {

        Objects.requireNonNull(refreshToken);
    }

    @Override
    public String toString() {

        return "LogoutCommand[PROTECTED]";
    }
}