package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.request.ChangePasswordRequest;
import com.northgate.simple.identity.base.dto.response.LoginResponse;

import java.util.UUID;

/** Changes the own password and returns a fresh token without the "change password" flag. */
public interface ChangePasswordTaskInterface {

    LoginResponse execute(UUID userId, ChangePasswordRequest request);
}
