package com.northgate.simple.mapper;

import java.util.Arrays;
import java.util.List;

import com.northgate.simple.bean.entity.User;
import com.northgate.simple.bean.response.UserResponse;

/** users row ↔ User ↔ UserResponse. Roles are stored comma separated. */
public final class UserMapper {

    private UserMapper() {
    }

    public static List<String> roles(User user) {
        return Arrays.stream(user.roles().split(",")).map(String::trim).filter(r -> !r.isEmpty()).toList();
    }

    public static UserResponse toResponse(User u) {
        return new UserResponse(u.id(), u.username(), u.email(), u.fullName(), roles(u), u.active(),
                u.mustChangePassword());
    }
}
