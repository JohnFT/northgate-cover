package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionPolicy;

public interface SessionPolicyProviderInterface {

    SessionPolicy getPolicy();
}