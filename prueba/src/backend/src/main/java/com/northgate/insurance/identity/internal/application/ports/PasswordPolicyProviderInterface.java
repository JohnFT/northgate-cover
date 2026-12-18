package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordPolicy;

public interface PasswordPolicyProviderInterface {
    PasswordPolicy getPolicy();
}
