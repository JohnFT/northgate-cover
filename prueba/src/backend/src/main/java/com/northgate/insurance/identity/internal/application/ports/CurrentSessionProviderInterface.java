package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;

public interface CurrentSessionProviderInterface {

    SessionId requireCurrentSession();
}