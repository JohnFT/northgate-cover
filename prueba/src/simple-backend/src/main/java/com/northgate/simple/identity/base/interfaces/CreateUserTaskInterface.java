package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.base.dto.response.CreateUserResponse;

/** Creates a user in the shared tables; the identification number is its initial password. */
public interface CreateUserTaskInterface {

    CreateUserResponse execute(CreateUserRequest request);
}
