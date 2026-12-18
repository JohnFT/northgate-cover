package com.northgate.simple.identity.base.marshaller;

import com.northgate.simple.identity.base.dto.response.LoginResponse;
import com.northgate.simple.identity.base.dto.response.RefreshTokenResponse;
import com.northgate.simple.identity.common.service.TokenService.SessionTokens;

/** Issued tokens → login and refresh responses (the refresh token itself goes in the cookie). */
public final class SessionMarshaller {

    private static final String BEARER = "Bearer";

    private SessionMarshaller() {
    }

    public static LoginResponse toLogin(SessionTokens tokens) {
        return new LoginResponse(tokens.accessToken(), BEARER, tokens.expiresIn(), tokens.accessExpiresAt(),
                tokens.sessionExpiresAt(), tokens.userId(), tokens.passwordChangeRequired());
    }

    public static RefreshTokenResponse toRefresh(SessionTokens tokens) {
        return new RefreshTokenResponse(tokens.accessToken(), BEARER, tokens.expiresIn(), tokens.accessExpiresAt(),
                tokens.sessionExpiresAt(), tokens.passwordChangeRequired());
    }
}
