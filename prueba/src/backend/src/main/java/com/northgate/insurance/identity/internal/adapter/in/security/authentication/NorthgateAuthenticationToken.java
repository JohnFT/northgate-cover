package com.northgate.insurance.identity.internal.adapter.in.security.authentication;

import java.util.Collection;
import java.util.Objects;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

public final class NorthgateAuthenticationToken
        extends AbstractAuthenticationToken {

    private final UserId principal;

    private final SessionId sessionId;

    private final boolean passwordChangeRequired;

    private NorthgateAuthenticationToken(
            UserId principal,
            SessionId sessionId,
            boolean passwordChangeRequired,
            Collection<? extends GrantedAuthority> authorities) {

        super(Objects.requireNonNull(authorities));

        this.principal = Objects.requireNonNull(principal);
        this.sessionId = Objects.requireNonNull(sessionId);
        this.passwordChangeRequired = passwordChangeRequired;

        super.setAuthenticated(true);
    }

    public static NorthgateAuthenticationToken authenticated(
            UserId principal,
            SessionId sessionId,
            boolean passwordChangeRequired,
            Collection<? extends GrantedAuthority> authorities) {

        return new NorthgateAuthenticationToken(
                principal,
                sessionId,
                passwordChangeRequired,
                authorities);
    }

    /**
     * The user signed in with a temporary password: only the endpoints that
     * let them change it are reachable.
     */
    public boolean isPasswordChangeRequired() {

        return passwordChangeRequired;
    }

    @Override
    public UserId getPrincipal() {

        return principal;
    }

    public SessionId getSessionId() {

        return sessionId;
    }

    @Override
    public Object getCredentials() {

        return null;
    }

    @Override
    public String getName() {

        return principal.value().toString();
    }

    @Override
    public void setAuthenticated(boolean authenticated) {

        if (authenticated) {

            throw new IllegalArgumentException(
                    "Cannot mark this token as authenticated");
        }

        super.setAuthenticated(false);
    }
}