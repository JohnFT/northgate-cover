package com.northgate.simple.identity.base.interfaces;

import java.util.UUID;

import com.northgate.simple.identity.base.dto.request.ChangePasswordRequest;

/** Changes the own password; the client signs in again afterwards. */
public interface ChangePasswordTaskInterface {

    void execute(UUID userId, ChangePasswordRequest request);
}
