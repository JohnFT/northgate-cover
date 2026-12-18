package com.northgate.simple.identity.base.task;

import com.northgate.simple.identity.base.dto.request.LoginRequest;
import com.northgate.simple.identity.base.dto.response.LoginResponse;
import com.northgate.simple.identity.base.interfaces.LoginTaskInterface;
import com.northgate.simple.identity.base.marshaller.UserMarshaller;
import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

import java.time.Clock;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Username or email + password → token, against the shared user tables. A valid
 * temporary password is activated and must then be changed. Same message for
 * every failure.
 */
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
    public LoginResponse execute(LoginRequest request) {
        var now = clock.instant();
        var account = users.findByLogin(request.username().strip()).map(u -> accounts.load(u.id()))
                .filter(a -> a.credentials() != null && a.user().active() && !a.credentials().locked(now))
                .orElseThrow(LoginTask::invalid);
        var credentials = account.credentials();
        if (!passwords.matches(request.password(), credentials.passwordHash())) {
            boolean temporary = credentials.hasValidTemporaryPassword(now)
                    && passwords.matches(request.password(), credentials.temporaryPasswordHash());
            if (!temporary) {
                throw invalid();
            }
            credentials.activateTemporaryPassword();
        }
        var token = tokens.issue(account.user(), credentials);
        return new LoginResponse(token.value(), token.expiresAt(),
                UserMarshaller.toResponse(account.user(), credentials));
    }

    private static ApiException invalid() {
        return ApiException.unauthorized("Invalid username or password");
    }
}
