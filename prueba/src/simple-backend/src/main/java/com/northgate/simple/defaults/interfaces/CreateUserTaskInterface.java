package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.CreateUserRequest;
import com.northgate.simple.defaults.beans.response.TemporaryPasswordResponse;

/**
 * Creates a user in the shared tables with a temporary password, returned only
 * in this response; it can be used in either backend.
 */
public interface CreateUserTaskInterface {

    TemporaryPasswordResponse execute(CreateUserRequest request);
}
