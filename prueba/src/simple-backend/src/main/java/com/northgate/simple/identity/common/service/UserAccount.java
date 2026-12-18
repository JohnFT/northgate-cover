package com.northgate.simple.identity.common.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;
import com.northgate.simple.identity.common.repository.UserCredentialsRepository;
import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.shared.exception.ApiException;

/** Loads a user together with its credentials, shared by the user tasks. */
@Component
public class UserAccount {

    private final UserRepository users;
    private final UserCredentialsRepository credentials;

    public UserAccount(UserRepository users, UserCredentialsRepository credentials) {
        this.users = users;
        this.credentials = credentials;
    }

    public Loaded load(UUID id) {
        return find(id).orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User " + id + " not found"));
    }

    public Optional<Loaded> find(UUID id) {
        return users.findById(id).map(user -> new Loaded(user, credentials.findById(id).orElse(null)));
    }

    public record Loaded(User user, UserCredentials credentials) {
    }
}
