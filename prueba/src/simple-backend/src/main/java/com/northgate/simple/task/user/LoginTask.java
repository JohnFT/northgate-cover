package com.northgate.simple.task.user;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.northgate.simple.bean.request.LoginRequest;
import com.northgate.simple.bean.response.LoginResponse;
import com.northgate.simple.config.TokenService;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.UserMapper;
import com.northgate.simple.repository.UserRepository;

/** Username or email + password → signed token. Same message for every failure. */
@Component
public class LoginTask {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public LoginTask(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    public LoginResponse execute(LoginRequest request) {
        var user = users.findByLogin(request.username().strip())
                .filter(u -> u.active() && passwords.matches(request.password(), u.passwordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid username or password"));
        var token = tokens.issue(user, user.mustChangePassword());
        return new LoginResponse(token.value(), token.expiresAt(), UserMapper.toResponse(user));
    }
}
