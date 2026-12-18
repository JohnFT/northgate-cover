package com.northgate.simple.identity.base.marshaller;

import com.northgate.simple.identity.base.dto.response.UserResponse;
import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;

import java.util.List;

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
