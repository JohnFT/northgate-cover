package com.northgate.simple.mapper;

import static com.northgate.simple.mapper.Rows.instant;
import static com.northgate.simple.mapper.Rows.uuid;

import java.util.Arrays;
import java.util.List;

import org.springframework.jdbc.core.RowMapper;

import com.northgate.simple.bean.entity.User;
import com.northgate.simple.bean.response.UserResponse;

/** users row ↔ User ↔ UserResponse. Roles are stored comma separated. */
public final class UserMapper {

    public static final RowMapper<User> ROW = (rs, n) -> new User(
            uuid(rs, "id"), rs.getString("username"), rs.getString("email"), rs.getString("first_name"),
            rs.getString("last_name"), rs.getString("password_hash"), rs.getString("roles"),
            rs.getBoolean("active"), rs.getBoolean("must_change_password"), instant(rs, "created_at"));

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
