package com.northgate.insurance.user.internal.application.services;

import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.domain.aggregates.User;

public class UserService implements UserServiceInterface {

    private final UserRepositoryInterface repository;

    public UserService(UserRepositoryInterface repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    public Optional<UserInformation> findById(UserId userId) {
        Objects.requireNonNull(userId, "User ID is required");

        return this.repository
                .findById(userId)
                .map(this::toAgentInformation);
    }

    @Override
    public Optional<UserInformation> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username is required");
        }

        return this.repository
                .findByUsername(username.strip())
                .map(this::toAgentInformation);
    }

    private UserInformation toAgentInformation(User agent) {
        return new UserInformation(
                agent.getId(),
                agent.getUsername(),
                agent.getFirstName(),
                agent.getLastName(),
                agent.isActive());
    }
}
