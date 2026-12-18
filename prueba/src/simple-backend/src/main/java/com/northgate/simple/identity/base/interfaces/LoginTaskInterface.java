package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.request.LoginRequest;
import com.northgate.simple.identity.base.dto.response.LoginResponse;

/**
 * Username or email + password → token, against the shared user tables. A valid
 * temporary password is activated and must then be changed. Same message for
 * every failure.
 */
public interface LoginTaskInterface {

    LoginResponse execute(LoginRequest request);
}
