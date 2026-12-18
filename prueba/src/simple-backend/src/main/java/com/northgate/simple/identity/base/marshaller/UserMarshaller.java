package com.northgate.simple.identity.base.marshaller;

import java.time.Instant;
import java.util.List;

import com.northgate.simple.identity.base.dto.response.CreateUserResponse;
import com.northgate.simple.identity.base.dto.response.CurrentUserResponse;
import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;
import com.northgate.simple.identity.common.service.RolePermissionService;

/** User entity → endpoint responses. */
public final class UserMarshaller {

    private UserMarshaller() {
    }

    public static CurrentUserResponse toCurrentUser(User user, UserCredentials credentials) {
        List<String> roles = roles(credentials);
        return new CurrentUserResponse(user.id(), user.username(), user.email(), user.firstName(), user.lastName(),
                user.fullName(), roles, RolePermissionService.permissions(roles),
                credentials != null && credentials.passwordChangeRequired());
    }

    public static CreateUserResponse toCreated(User user, UserCredentials credentials, Instant initialExpiresAt) {
        return new CreateUserResponse(user.id(), user.username(), user.email(), roles(credentials), initialExpiresAt);
    }

    private static List<String> roles(UserCredentials credentials) {
        return credentials == null ? List.of() : credentials.roles().stream().sorted().toList();
    }
}
