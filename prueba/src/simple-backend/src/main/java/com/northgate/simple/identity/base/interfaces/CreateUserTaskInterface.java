package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.base.dto.response.TemporaryPasswordResponse;

/**
 * Creates a user in the shared tables with a temporary password, returned only
 * in this response; it can be used in either backend.
 */
public interface CreateUserTaskInterface {

    TemporaryPasswordResponse execute(CreateUserRequest request);
}
