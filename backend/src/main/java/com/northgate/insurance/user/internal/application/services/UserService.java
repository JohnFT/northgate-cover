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
                .map(this::toUserInformation);
    }

    @Override
    public Optional<UserInformation> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username is required");
        }

        return this.repository
                .findByUsername(username.strip())
                .map(this::toUserInformation);
    }

    @Override
    public Optional<UserInformation> findByUsernameOrEmail(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException(
                    "Login is required");
        }

        var byUsername = this.repository.findByUsername(login.strip());

        if (byUsername.isPresent()) {
            return byUsername.map(this::toUserInformation);
        }

        String email;

        try {
            email = User.normalizeEmail(login);
        } catch (IllegalArgumentException notAnEmail) {
            return Optional.empty();
        }

        return this.repository
                .findByEmail(email)
                .map(this::toUserInformation);
    }

    private UserInformation toUserInformation(User user) {
        return new UserInformation(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.isActive());
    }
}
