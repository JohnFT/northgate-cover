package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;

public interface RefreshTokenGeneratorInterface {

    RefreshToken generate();
}