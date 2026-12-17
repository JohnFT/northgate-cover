package com.northgate.insurance.identity.internal.application.commands.refreshtoken;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;

public record RefreshTokenCommand(

        RefreshToken refreshToken

) {

    public RefreshTokenCommand {

        Objects.requireNonNull(refreshToken);
    }

    @Override
    public String toString() {

        return "RefreshTokenCommand[PROTECTED]";
    }
}