package com.northgate.simple.identity.base.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.base.dto.response.CreateUserResponse;
import com.northgate.simple.identity.base.dto.response.RoleResponse;
import com.northgate.simple.identity.base.interfaces.CreateUserTaskInterface;
import com.northgate.simple.identity.base.interfaces.ListRolesTaskInterface;

import jakarta.validation.Valid;

/** User administration (USER_CREATE / ROLE_ASSIGN, enforced in SecurityConfig). */
@RestController
public class UserController {

    private final CreateUserTaskInterface create;
    private final ListRolesTaskInterface roles;

    public UserController(CreateUserTaskInterface create, ListRolesTaskInterface roles) {
        this.create = create;
        this.roles = roles;
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateUserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return create.execute(request);
    }

    @GetMapping("/api/roles")
    public List<RoleResponse> roles() {
        return roles.execute();
    }
}
