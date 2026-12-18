package com.northgate.simple.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.bean.request.ChangePasswordRequest;
import com.northgate.simple.bean.request.LoginRequest;
import com.northgate.simple.bean.response.LoginResponse;
import com.northgate.simple.bean.response.UserResponse;
import com.northgate.simple.task.user.ChangePasswordTask;
import com.northgate.simple.task.user.ListUsersTask;
import com.northgate.simple.task.user.LoginTask;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginTask login;
    private final ChangePasswordTask changePassword;
    private final ListUsersTask users;

    public AuthController(LoginTask login, ChangePasswordTask changePassword, ListUsersTask users) {
        this.login = login;
        this.changePassword = changePassword;
        this.users = users;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return login.execute(request);
    }

    @PostMapping("/password")
    public LoginResponse changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        return changePassword.execute(Actor.of(jwt), request);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return users.one(Actor.of(jwt));
    }
}
