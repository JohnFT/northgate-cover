package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

public interface RefreshTokenHasherInterface {

    RefreshTokenHash hash(RefreshToken refreshToken);
}