package com.northgate.simple.defaults.tasks.user;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.beans.request.CreateUserRequest;
import com.northgate.simple.defaults.beans.response.TemporaryPasswordResponse;
import com.northgate.simple.defaults.config.SimpleProperties;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.interfaces.CreateUserTaskInterface;
import com.northgate.simple.defaults.mappers.UserMapper;
import com.northgate.simple.defaults.marshallers.UserMarshaller;
import com.northgate.simple.defaults.models.entity.UserCredentials;
import com.northgate.simple.defaults.repositories.UserCredentialsRepository;
import com.northgate.simple.defaults.repositories.UserRepository;

/**
 * Creates a user in the shared tables with a temporary password, returned only
 * in this response; it can be used in either backend.
 */
@Component
public class CreateUserTask implements CreateUserTaskInterface {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final UserCredentialsRepository credentials;
    private final PasswordEncoder passwords;
    private final SimpleProperties properties;
    private final Clock clock;

    public CreateUserTask(UserRepository users, UserCredentialsRepository credentials, PasswordEncoder passwords,
            SimpleProperties properties, Clock clock) {
        this.users = users;
        this.credentials = credentials;
        this.passwords = passwords;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TemporaryPasswordResponse execute(CreateUserRequest request) {
        var now = clock.instant();
        var user = UserMapper.toEntity(request, now);
        if (users.existsByUsernameOrEmail(user.username(), user.email())) {
            throw ApiException.conflict("USER_ALREADY_EXISTS", "Username or email already in use");
        }
        String temporary = randomPassword();
        var roles = request.roles().stream().map(Enum::name).collect(Collectors.toSet());
        users.save(user);
        var created = credentials.save(new UserCredentials(user.id(), passwords.encode(randomPassword() + randomPassword()),
                passwords.encode(temporary), now.plus(properties.temporaryPasswordTtl()), roles, now));
        return new TemporaryPasswordResponse(UserMarshaller.toResponse(user, created), temporary);
    }

    static String randomPassword() {
        var builder = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }
}
