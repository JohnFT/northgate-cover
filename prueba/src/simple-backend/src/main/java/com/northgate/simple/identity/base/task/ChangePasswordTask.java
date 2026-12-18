package com.northgate.simple.identity.base.task;

import java.time.Clock;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.identity.base.dto.request.ChangePasswordRequest;
import com.northgate.simple.identity.base.interfaces.ChangePasswordTaskInterface;
import com.northgate.simple.identity.common.service.PasswordPolicyService;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

@Component
public class ChangePasswordTask implements ChangePasswordTaskInterface {

    private final UserAccount accounts;
    private final PasswordEncoder passwords;
    private final PasswordPolicyService policy;
    private final Clock clock;

    public ChangePasswordTask(UserAccount accounts, PasswordEncoder passwords, PasswordPolicyService policy,
            Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void execute(UUID userId, ChangePasswordRequest request) {
        var credentials = accounts.load(userId).credentials();
        if (credentials == null || !passwords.matches(request.currentPassword(), credentials.passwordHash())) {
            throw ApiException.invalid("INVALID_PASSWORD", "The current password is not correct");
        }
        policy.validate(request.newPassword());
        if (request.currentPassword().equals(request.newPassword())) {
            throw ApiException.invalid("PASSWORD_REUSE_NOT_ALLOWED", "The new password must be different");
        }
        credentials.changePassword(passwords.encode(request.newPassword()), clock.instant());
    }
}
