package com.northgate.insurance.user.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.aggregates.User;

public interface UserRepositoryInterface {

    Optional<User> findById(UserId agentId);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByDocumentNumber(String documentNumber);

    void save(User agent);
}
