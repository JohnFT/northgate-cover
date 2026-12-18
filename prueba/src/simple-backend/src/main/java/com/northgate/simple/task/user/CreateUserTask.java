package com.northgate.simple.task.user;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.bean.entity.User;
import com.northgate.simple.bean.request.CreateUserRequest;
import com.northgate.simple.bean.response.TemporaryPasswordResponse;
import com.northgate.simple.exception.ApiException;
import com.northgate.simple.mapper.UserMapper;
import com.northgate.simple.repository.UserRepository;

/** Creates a user with a random temporary password, returned only in this response. */
@Component
public class CreateUserTask {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final Clock clock;

    public CreateUserTask(UserRepository users, PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.clock = clock;
    }

    @Transactional
    public TemporaryPasswordResponse execute(CreateUserRequest request) {
        String email = request.email() == null || request.email().isBlank() ? null : request.email().strip();
        if (users.existsByUsernameOrEmail(request.username().strip(), email)) {
            throw ApiException.conflict("USER_ALREADY_EXISTS", "Username or email already in use");
        }
        String temporary = temporaryPassword();
        var user = new User(UUID.randomUUID(), request.username().strip(), email, request.firstName().strip(),
                request.lastName().strip(), passwords.encode(temporary),
                request.roles().stream().distinct().map(Enum::name).collect(Collectors.joining(",")), true, true,
                clock.instant());
        users.insert(user);
        return new TemporaryPasswordResponse(UserMapper.toResponse(user), temporary);
    }

    static String temporaryPassword() {
        var builder = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }
}
