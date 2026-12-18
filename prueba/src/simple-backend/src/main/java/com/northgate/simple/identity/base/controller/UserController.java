package com.northgate.simple.identity.base.controller;

import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.base.dto.response.TemporaryPasswordResponse;
import com.northgate.simple.identity.base.dto.response.UserResponse;
import com.northgate.simple.identity.base.interfaces.CreateUserTaskInterface;
import com.northgate.simple.identity.base.interfaces.ListUsersTaskInterface;
import com.northgate.simple.identity.base.interfaces.SetUserActiveTaskInterface;
import com.northgate.simple.shared.web.Actor;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final CreateUserTaskInterface create;
    private final ListUsersTaskInterface list;
    private final SetUserActiveTaskInterface setActive;

    public UserController(CreateUserTaskInterface create, ListUsersTaskInterface list, SetUserActiveTaskInterface setActive) {
        this.create = create;
        this.list = list;
        this.setActive = setActive;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemporaryPasswordResponse create(@Valid @RequestBody CreateUserRequest request) {
        return create.execute(request);
    }

    @GetMapping
    public List<UserResponse> list() {
        return list.execute();
    }

    @PostMapping("/{id}/disable")
    public UserResponse disable(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return setActive.execute(id, false, Actor.of(jwt));
    }

    @PostMapping("/{id}/enable")
    public UserResponse enable(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return setActive.execute(id, true, Actor.of(jwt));
    }
}
