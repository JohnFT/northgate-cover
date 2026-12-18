package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.response.UserResponse;

import java.util.List;
import java.util.UUID;

/** Contract of ListUsersTask. */
public interface ListUsersTaskInterface {

    List<UserResponse> execute();

    UserResponse one(UUID id);
}
