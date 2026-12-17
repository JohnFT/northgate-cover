package com.northgate.insurance.identity.internal.application.models;

import java.util.Objects;

import com.northgate.insurance.identity.internal.domain.valueobjects.SessionId;
import com.northgate.insurance.user.api.models.UserId;

public record RefreshTokenSessionReference(

        SessionId sessionId,

        UserId userId

) {

    public RefreshTokenSessionReference {

        Objects.requireNonNull(sessionId);
        Objects.requireNonNull(userId);
    }
}