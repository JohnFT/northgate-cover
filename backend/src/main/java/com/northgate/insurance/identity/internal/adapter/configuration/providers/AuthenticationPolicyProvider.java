package com.northgate.insurance.identity.internal.adapter.configuration.providers;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.AuthenticationPolicy;

public class AuthenticationPolicyProvider
        implements AuthenticationPolicyProviderInterface {

    private final AuthenticationPolicy policy;

    public AuthenticationPolicyProvider(
            AuthenticationPolicy policy) {
        this.policy = Objects.requireNonNull(
                policy,
                "Authentication policy is required");
    }

    @Override
    public AuthenticationPolicy getPolicy() {
        return this.policy;
    }
}
