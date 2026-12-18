package com.northgate.simple.task.user;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.response.UserResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.repository.UserRepository;

/** Enables or disables a user. Administrators cannot disable themselves. */
@Component
public class SetUserActiveTask {

    private final UserRepository users;
    private final ListUsersTask read;

    public SetUserActiveTask(UserRepository users, ListUsersTask read) {
        this.users = users;
        this.read = read;
    }

    @Transactional
    public UserResponse execute(UUID id, boolean active, UUID actor) {
        if (!active && id.equals(actor)) {
            throw ApiException.conflict("CANNOT_DISABLE_SELF", "You cannot disable your own user");
        }
        read.one(id);
        users.setActive(id, active);
        return read.one(id);
    }
}
