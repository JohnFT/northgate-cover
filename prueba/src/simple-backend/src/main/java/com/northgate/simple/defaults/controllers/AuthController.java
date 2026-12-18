package com.northgate.simple.defaults.controllers;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.defaults.beans.request.ChangePasswordRequest;
import com.northgate.simple.defaults.beans.request.LoginRequest;
import com.northgate.simple.defaults.beans.response.LoginResponse;
import com.northgate.simple.defaults.beans.response.UserResponse;
import com.northgate.simple.defaults.interfaces.ChangePasswordTaskInterface;
import com.northgate.simple.defaults.interfaces.ListUsersTaskInterface;
import com.northgate.simple.defaults.interfaces.LoginTaskInterface;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginTaskInterface login;
    private final ChangePasswordTaskInterface changePassword;
    private final ListUsersTaskInterface users;

    public AuthController(LoginTaskInterface login, ChangePasswordTaskInterface changePassword, ListUsersTaskInterface users) {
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
