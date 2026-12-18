package com.northgate.insurance.identity.internal.adapter.in.web.mappers;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.CurrentUserResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.LoginResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.RefreshTokenResponse;
import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;
import com.northgate.insurance.identity.internal.application.models.CurrentUserInformation;

public class AuthenticationResponseMapper {

    private static final String TOKEN_TYPE = "Bearer";

    private final Clock clock;

    public AuthenticationResponseMapper(Clock clock) {

        this.clock = Objects.requireNonNull(clock);
    }

    public LoginResponse toLoginResponse(
            AuthenticationTokenResult result) {

        Objects.requireNonNull(result);

        return new LoginResponse(
                result.userId().value(),
                result.accessToken().value(),
                TOKEN_TYPE,
                calculateExpiresIn(result),
                result.accessTokenExpiresAt(),
                result.sessionExpiresAt(),
                result.passwordChangeRequired());
    }

    public RefreshTokenResponse toRefreshTokenResponse(
            AuthenticationTokenResult result) {

        Objects.requireNonNull(result);

        return new RefreshTokenResponse(
                result.accessToken().value(),
                TOKEN_TYPE,
                calculateExpiresIn(result),
                result.accessTokenExpiresAt(),
                result.sessionExpiresAt(),
                result.passwordChangeRequired());
    }

    private long calculateExpiresIn(
            AuthenticationTokenResult result) {

        return Math.max(
                0,
                Duration.between(
                        clock.instant(),
                        result.accessTokenExpiresAt())
                        .toSeconds());
    }

    public CurrentUserResponse toCurrentUserResponse(
            CurrentUserInformation information) {

        var roles = information.roles()
                .stream()
                .map(Enum::name)
                .sorted()
                .toList();

        var permissions = information.permissions()
                .stream()
                .map(Enum::name)
                .sorted()
                .toList();

        return new CurrentUserResponse(
                information.userId().value(),
                information.username(),
                information.email(),
                information.firstName(),
                information.lastName(),
                information.fullName(),
                roles,
                permissions,
                information.passwordChangeRequired());
    }
}