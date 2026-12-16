package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.domain.valueobjects.AuthenticationPolicy;

public interface AuthenticationPolicyProviderInterface {

    AuthenticationPolicy getPolicy();
}