package com.northgate.simple.identity.base.task;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.identity.base.dto.request.CreateUserRequest;
import com.northgate.simple.identity.base.dto.response.CreateUserResponse;
import com.northgate.simple.identity.base.interfaces.CreateUserTaskInterface;
import com.northgate.simple.identity.base.mapper.UserMapper;
import com.northgate.simple.identity.base.marshaller.UserMarshaller;
import com.northgate.simple.identity.common.entity.UserCredentials;
import com.northgate.simple.identity.common.repository.UserCredentialsRepository;
import com.northgate.simple.identity.common.repository.UserRepository;
import com.northgate.simple.shared.exception.ApiException;

/**
 * Like the main backend: the identification number is stored as a temporary
 * password valid for the initial TTL; the first sign-in activates it and forces
 * a change. The normal password hash starts unusable.
 */
@Component
public class CreateUserTask implements CreateUserTaskInterface {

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
    public CreateUserResponse execute(CreateUserRequest request) {
        var now = clock.instant();
        var user = UserMapper.toEntity(request, now);
        if (users.existsByUsernameOrEmail(user.username(), user.email())) {
            throw ApiException.conflict("USER_ALREADY_EXISTS", "Username or email already in use");
        }
        var expiresAt = now.plus(properties.passwords().initialTtl());
        var roles = request.roles().stream().map(Enum::name).collect(Collectors.toSet());
        users.save(user);
        var created = credentials.save(new UserCredentials(user.id(), passwords.encode(unusablePassword()),
                passwords.encode(request.idNumber().strip()), expiresAt, roles, now));
        return UserMarshaller.toCreated(user, created, expiresAt);
    }

    private static String unusablePassword() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
