package com.northgate.simple.identity.base.task;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.identity.base.dto.request.IssueTemporaryPasswordRequest;
import com.northgate.simple.identity.base.dto.response.TemporaryPasswordRecipientResponse;
import com.northgate.simple.identity.base.interfaces.IssueTemporaryPasswordTaskInterface;
import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.identity.common.service.PasswordPolicyService;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

/**
 * Same rules as the main backend: only active users with an email; one emailed
 * password per reissue interval (an initial password, which lives longer than
 * the temporary TTL, never blocks the first email).
 */
@Component
public class IssueTemporaryPasswordTask implements IssueTemporaryPasswordTaskInterface {

    private final UserRepository users;
    private final UserAccount accounts;
    private final PasswordEncoder passwords;
    private final PasswordPolicyService policy;
    private final SimpleProperties properties;
    private final Clock clock;

    public IssueTemporaryPasswordTask(UserRepository users, UserAccount accounts, PasswordEncoder passwords,
            PasswordPolicyService policy, SimpleProperties properties, Clock clock) {
        this.users = users;
        this.accounts = accounts;
        this.passwords = passwords;
        this.policy = policy;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Optional<TemporaryPasswordRecipientResponse> execute(String serviceKey,
            IssueTemporaryPasswordRequest request) {
        requireServiceKey(serviceKey);
        policy.validate(request.temporaryPassword());
        var now = clock.instant();
        var ttl = properties.passwords().temporaryTtl();
        var account = users.findByLogin(request.login().strip()).map(u -> accounts.load(u.id()))
                .filter(a -> a.credentials() != null && a.user().active() && a.user().email() != null);
        if (account.isEmpty()) {
            return Optional.empty();
        }
        var credentials = account.get().credentials();
        if (credentials.hasValidTemporaryPassword(now)) {
            var issuedAt = credentials.temporaryPasswordExpiresAt().minus(ttl);
            if (!issuedAt.isAfter(now) && now.isBefore(issuedAt.plus(properties.passwords().reissueInterval()))) {
                return Optional.empty();
            }
        }
        var expiresAt = now.plus(ttl);
        credentials.issueTemporaryPassword(passwords.encode(request.temporaryPassword()), expiresAt);
        var user = account.get().user();
        return Optional.of(new TemporaryPasswordRecipientResponse(user.email(), user.firstName(), user.lastName(),
                expiresAt));
    }

    private void requireServiceKey(String given) {
        String expected = properties.serviceKey();
        if (expected == null || expected.isBlank() || given == null || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("INVALID_SERVICE_KEY", "A valid service key is required");
        }
    }
}
