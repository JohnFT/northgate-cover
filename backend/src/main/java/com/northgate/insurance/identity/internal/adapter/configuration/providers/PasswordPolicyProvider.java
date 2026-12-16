package com.northgate.insurance.identity.internal.adapter.configuration.providers;

import java.util.Objects;

import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordPolicy;

public class PasswordPolicyProvider
        implements PasswordPolicyProviderInterface {

    private final PasswordPolicy policy;

    public PasswordPolicyProvider(PasswordPolicy policy) {
        this.policy = Objects.requireNonNull(
                policy,
                "Password policy is required");
    }

    @Override
    public PasswordPolicy getPolicy() {
        return this.policy;
    }
}