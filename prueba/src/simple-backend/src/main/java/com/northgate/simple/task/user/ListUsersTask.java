package com.northgate.simple.task.user;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.bean.response.UserResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.UserMapper;
import com.northgate.simple.repository.UserRepository;

@Component
public class ListUsersTask {

    private final UserRepository users;

    public ListUsersTask(UserRepository users) {
        this.users = users;
    }

    public List<UserResponse> execute() {
        return users.findAllByOrderByUsername().stream().map(UserMapper::toResponse).toList();
    }

    public UserResponse one(UUID id) {
        return users.findById(id).map(UserMapper::toResponse)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User " + id + " not found"));
    }
}
