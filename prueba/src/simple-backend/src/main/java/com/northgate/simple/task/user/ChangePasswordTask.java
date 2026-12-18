package com.northgate.simple.task.user;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.request.ChangePasswordRequest;
import com.northgate.simple.bean.response.LoginResponse;
import com.northgate.simple.config.TokenService;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.UserMapper;
import com.northgate.simple.repository.UserRepository;

/** Changes the own password and returns a fresh token without the "change password" flag. */
@Component
public class ChangePasswordTask {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public ChangePasswordTask(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    @Transactional
    public LoginResponse execute(UUID userId, ChangePasswordRequest request) {
        var user = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        if (!passwords.matches(request.currentPassword(), user.passwordHash())) {
            throw ApiException.invalid("INVALID_CURRENT_PASSWORD", "The current password is not correct");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw ApiException.invalid("PASSWORD_NOT_CHANGED", "The new password must be different");
        }
        users.updatePassword(userId, passwords.encode(request.newPassword()), false);
        var updated = users.findById(userId).orElseThrow();
        var token = tokens.issue(updated, false);
        return new LoginResponse(token.value(), token.expiresAt(), UserMapper.toResponse(updated));
    }
}
