package com.northgate.insurance.identity.internal.application.ports;

import java.time.Instant;
import java.util.UUID;

import com.northgate.insurance.identity.internal.application.models.AccessToken;
import com.northgate.insurance.user.api.models.UserId;

public interface AccessTokenGeneratorInterface {

    AccessToken generate(
            UserId userId,
            UUID sessionId,
            Instant sessionExpiresAt);
}