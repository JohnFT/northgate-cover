package com.northgate.insurance.identity.internal.adapter.in.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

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

        if (!(authentication instanceof JwtAuthenticationToken token)
                || !authentication.isAuthenticated()) {
            throw authenticationFailed();
        }

        String sessionId = token.getToken()
                .getClaimAsString("sid");

        if (sessionId == null || sessionId.isBlank()) {
            throw authenticationFailed();
        }

        try {
            return SessionId.of(sessionId);
        } catch (IllegalArgumentException exception) {
            throw authenticationFailed();
        }
    }

    private BusinessException authenticationFailed() {

        return new BusinessException(
                ErrorCode.AUTHENTICATION_FAILED,
                "Authentication failed");
    }
}