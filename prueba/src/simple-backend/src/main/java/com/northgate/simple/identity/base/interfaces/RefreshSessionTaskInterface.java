package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.common.service.TokenService.SessionTokens;

/** Refresh token → new access and refresh tokens in the same session, if the user can still sign in. */
public interface RefreshSessionTaskInterface {

    SessionTokens execute(String refreshToken);
}
