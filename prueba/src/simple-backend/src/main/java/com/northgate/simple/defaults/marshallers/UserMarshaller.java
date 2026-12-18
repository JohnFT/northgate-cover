package com.northgate.simple.defaults.marshallers;

import java.util.List;

import com.northgate.simple.defaults.beans.response.UserResponse;
import com.northgate.simple.defaults.models.entity.User;
import com.northgate.simple.defaults.models.entity.UserCredentials;

/** User entity → endpoint response. */
public final class UserMarshaller {

    private UserMarshaller() {
    }

    public static UserResponse toResponse(User user, UserCredentials credentials) {
        List<String> roles = credentials == null ? List.of() : credentials.roles().stream().sorted().toList();
        return new UserResponse(user.id(), user.username(), user.email(), user.fullName(), roles, user.active(),
                credentials != null && credentials.passwordChangeRequired());
    }
}
