package com.northgate.insurance.identity.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.user.api.models.UserId;

public interface UserCredentialsRepositoryInterface {

    Optional<UserCredentials> findById(UserId userId);

    boolean existsById(UserId userId);

    void save(UserCredentials credentials);
}
