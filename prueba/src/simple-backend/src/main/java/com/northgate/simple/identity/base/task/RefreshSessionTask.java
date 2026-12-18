package com.northgate.simple.identity.base.task;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.identity.base.interfaces.RefreshSessionTaskInterface;
import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.identity.common.service.TokenService.SessionTokens;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

/** Reads roles and status again, so a deactivated user or a role change takes effect on the next refresh. */
@Component
public class RefreshSessionTask implements RefreshSessionTaskInterface {

    private final TokenService tokens;
    private final UserAccount accounts;
    private final Clock clock;

    public RefreshSessionTask(TokenService tokens, UserAccount accounts, Clock clock) {
        this.tokens = tokens;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public SessionTokens execute(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "The session is no longer valid");
        }
        var claims = tokens.readRefresh(refreshToken);
        var account = accounts.find(claims.userId())
                .filter(a -> a.credentials() != null && a.user().active()
                        && !a.credentials().locked(clock.instant()))
                .orElseThrow(() -> ApiException.unauthorized("SESSION_NOT_ACTIVE", "The session is no longer valid"));
        return tokens.issue(account.user(), account.credentials(), claims.sessionExpiresAt());
    }
}
