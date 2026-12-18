package com.northgate.simple.identity.base.interfaces;

import com.northgate.simple.identity.base.dto.response.UserResponse;

import java.util.UUID;

/** Enables or disables a user. Administrators cannot disable themselves. */
public interface SetUserActiveTaskInterface {

    UserResponse execute(UUID id, boolean active, UUID actor);
}
