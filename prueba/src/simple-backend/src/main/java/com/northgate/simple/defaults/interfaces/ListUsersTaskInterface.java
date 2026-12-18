package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.UserResponse;
import java.util.List;
import java.util.UUID;

/** Contract of ListUsersTask. */
public interface ListUsersTaskInterface {

    List<UserResponse> execute();

    UserResponse one(UUID id);
}
