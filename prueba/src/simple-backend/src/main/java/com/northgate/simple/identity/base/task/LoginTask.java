package com.northgate.simple.identity.base.task;

import java.time.Clock;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.identity.base.dto.request.LoginRequest;
import com.northgate.simple.identity.base.interfaces.LoginTaskInterface;
import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.identity.common.service.TokenService.SessionTokens;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

/** Same answer for every failure, so a login cannot be probed. */
@Component
public class LoginTask implements LoginTaskInterface {

    private final UserRepository users;
    private final UserAccount accounts;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final Clock clock;

    public LoginTask(UserRepository users, UserAccount accounts, PasswordEncoder passwords, TokenService tokens,
            Clock clock) {
        this.users = users;
        this.accounts = accounts;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
    }

    @Override
    @Transactional
    public SessionTokens execute(LoginRequest request) {
        var now = clock.instant();
        var account = users.findByLogin(request.username().strip()).map(u -> accounts.load(u.id()))
                .filter(a -> a.credentials() != null && a.user().active() && !a.credentials().locked(now))
                .orElseThrow(LoginTask::failed);
        var credentials = account.credentials();
        if (!passwords.matches(request.password(), credentials.passwordHash())) {
            boolean temporary = credentials.hasValidTemporaryPassword(now)
                    && passwords.matches(request.password(), credentials.temporaryPasswordHash());
            if (!temporary) {
                throw failed();
            }
            credentials.activateTemporaryPassword();
        }
        return tokens.open(account.user(), credentials);
    }

    private static ApiException failed() {
        return ApiException.unauthorized("AUTHENTICATION_FAILED", "Invalid username or password");
    }
}
