package com.northgate.insurance.identity.internal.adapter.in.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.northgate.insurance.identity.internal.adapter.in.security.authentication.NorthgateAuthenticationToken;
import com.northgate.insurance.identity.internal.application.ports.CurrentSessionProviderInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class CurrentSessionProvider
        implements CurrentSessionProviderInterface {

    @Override
    public SessionId requireCurrentSession() {

        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        // The JWT converter authenticates requests as a
        // NorthgateAuthenticationToken, whose session was validated against
        // the write model.
        if (!(authentication instanceof NorthgateAuthenticationToken token)
                || !authentication.isAuthenticated()) {
            throw authenticationFailed();
        }

        return token.getSessionId();
    }

    private BusinessException authenticationFailed() {

        return new BusinessException(
                ErrorCode.AUTHENTICATION_FAILED,
                "Authentication failed");
    }
}