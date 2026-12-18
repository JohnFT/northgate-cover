package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.UserResponse;
import java.util.UUID;

/** Enables or disables a user. Administrators cannot disable themselves. */
public interface SetUserActiveTaskInterface {

    UserResponse execute(UUID id, boolean active, UUID actor);
}
