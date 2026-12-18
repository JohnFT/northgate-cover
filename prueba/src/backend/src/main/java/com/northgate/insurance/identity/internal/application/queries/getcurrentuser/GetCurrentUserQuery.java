package com.northgate.insurance.identity.internal.application.queries.getcurrentuser;

import java.util.Objects;

import com.northgate.insurance.user.api.models.UserId;

public record GetCurrentUserQuery(

        UserId userId

) {

    public GetCurrentUserQuery {

        Objects.requireNonNull(userId);
    }
}