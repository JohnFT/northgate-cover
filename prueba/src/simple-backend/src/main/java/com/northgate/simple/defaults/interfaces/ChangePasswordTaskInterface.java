package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.ChangePasswordRequest;
import com.northgate.simple.defaults.beans.response.LoginResponse;
import java.util.UUID;

/** Changes the own password and returns a fresh token without the "change password" flag. */
public interface ChangePasswordTaskInterface {

    LoginResponse execute(UUID userId, ChangePasswordRequest request);
}
