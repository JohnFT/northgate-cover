package com.northgate.simple.defaults.tasks.user;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.models.entity.User;
import com.northgate.simple.defaults.models.entity.UserCredentials;
import com.northgate.simple.defaults.repositories.UserCredentialsRepository;
import com.northgate.simple.defaults.repositories.UserRepository;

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
        var user = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User " + id + " not found"));
        return new Loaded(user, credentials.findById(id).orElse(null));
    }

    public record Loaded(User user, UserCredentials credentials) {
    }
}
