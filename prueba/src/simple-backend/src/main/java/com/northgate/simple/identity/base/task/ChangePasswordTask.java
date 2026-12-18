package com.northgate.simple.identity.base.task;

import com.northgate.simple.identity.base.dto.request.ChangePasswordRequest;
import com.northgate.simple.identity.base.dto.response.LoginResponse;
import com.northgate.simple.identity.base.interfaces.ChangePasswordTaskInterface;
import com.northgate.simple.identity.base.marshaller.UserMarshaller;
import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

import java.time.Clock;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Changes the own password and returns a fresh token without the "change password" flag. */
@Component
public class ChangePasswordTask implements ChangePasswordTaskInterface {

    private final UserAccount accounts;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final Clock clock;

    public ChangePasswordTask(UserAccount accounts, PasswordEncoder passwords, TokenService tokens, Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
    }

    @Override
    @Transactional
    public LoginResponse execute(UUID userId, ChangePasswordRequest request) {
        var account = accounts.load(userId);
        var credentials = account.credentials();
        if (credentials == null || !passwords.matches(request.currentPassword(), credentials.passwordHash())) {
            throw ApiException.invalid("INVALID_CURRENT_PASSWORD", "The current password is not correct");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw ApiException.invalid("PASSWORD_NOT_CHANGED", "The new password must be different");
        }
        credentials.changePassword(passwords.encode(request.newPassword()), clock.instant());
        var token = tokens.issue(account.user(), credentials);
        return new LoginResponse(token.value(), token.expiresAt(),
                UserMarshaller.toResponse(account.user(), credentials));
    }
}
