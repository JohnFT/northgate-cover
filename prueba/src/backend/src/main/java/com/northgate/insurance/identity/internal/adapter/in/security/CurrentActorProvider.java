package com.northgate.insurance.identity.internal.adapter.in.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;

public class CurrentActorProvider
        implements CurrentActorProviderInterface {

    @Override
    public UserId requireCurrentActor() {

        var authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw authenticationFailed();
        }

        if (!(authentication.getPrincipal() instanceof UserId userId)) {

            throw authenticationFailed();
        }

        return userId;
    }

    private BusinessException authenticationFailed() {

        return new BusinessException(
                ErrorCode.AUTHENTICATION_FAILED,
                "Authentication is required");
    }
}