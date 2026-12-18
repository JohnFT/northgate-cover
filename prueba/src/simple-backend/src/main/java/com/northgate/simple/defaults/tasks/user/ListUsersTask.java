package com.northgate.simple.defaults.tasks.user;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.beans.response.UserResponse;
import com.northgate.simple.defaults.interfaces.ListUsersTaskInterface;
import com.northgate.simple.defaults.marshallers.UserMarshaller;
import com.northgate.simple.defaults.models.entity.UserCredentials;
import com.northgate.simple.defaults.repositories.UserCredentialsRepository;
import com.northgate.simple.defaults.repositories.UserRepository;

@Component
public class ListUsersTask implements ListUsersTaskInterface {

    private final UserRepository users;
    private final UserCredentialsRepository credentials;
    private final UserAccount accounts;

    public ListUsersTask(UserRepository users, UserCredentialsRepository credentials, UserAccount accounts) {
        this.users = users;
        this.credentials = credentials;
        this.accounts = accounts;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> execute() {
        var byId = credentials.findAll().stream()
                .collect(Collectors.toMap(UserCredentials::userId, Function.identity()));
        return users.findAllByOrderByUsername().stream()
                .map(u -> UserMarshaller.toResponse(u, byId.get(u.id()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse one(UUID id) {
        var account = accounts.load(id);
        return UserMarshaller.toResponse(account.user(), account.credentials());
    }
}
