package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.request.LoginRequest;
import com.northgate.simple.identity.common.service.TokenService.SessionTokens;

/**
 * Username or email + password → a new session, against the shared user
 * tables. A valid temporary password is activated and must then be changed.
 */
public interface LoginTaskInterface {

    SessionTokens execute(LoginRequest request);
}
