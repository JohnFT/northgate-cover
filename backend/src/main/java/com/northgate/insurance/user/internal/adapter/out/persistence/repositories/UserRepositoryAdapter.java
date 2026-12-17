package com.northgate.insurance.user.internal.adapter.out.persistence.repositories;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.adapter.out.persistence.mappers.UserMapper;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.domain.aggregates.User;

import jakarta.transaction.Transactional;

public class UserRepositoryAdapter implements UserRepositoryInterface {

    private static final Set<String> UNIQUE_CONSTRAINTS = Set.of(
            "uk_users_username",
            "uk_users_email",
            "uk_users_id_number");

    private final UserJpaRepository repository;
    private final UserMapper mapper;

    public UserRepositoryAdapter(
            UserJpaRepository repository,
            UserMapper mapper) {
        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
    }

    @Override
    public Optional<User> findById(UserId userId) {
        return repository.findById(userId.value())
                .map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return repository.findByUsername(username)
                .map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return repository.findByEmail(email)
                .map(mapper::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return repository.existsByEmail(email);
    }

    @Override
    public boolean existsByUsername(String username) {
        return repository.existsByUsername(username);
    }

    @Override
    public boolean existsByDocumentNumber(String idtNumber) {
        return repository.existsByIdNumber(
                idtNumber);
    }

    @Override
    @Transactional
    public void save(User user) {
        var existing = repository.findById(
                user.getId().value());

        if (existing.isEmpty()) {
            insert(user);
            return;
        }

        var entity = existing.get();

        if (entity.getVersion() != user.getOriginalVersion()) {
            throw new ConcurrentModificationException(
                    "User: " + user.getId().toString());
        }

        mapper.updateEntity(user, entity);
    }

    private void insert(User user) {

        try {

            repository.saveAndFlush(mapper.toEntity(user));

        } catch (DataIntegrityViolationException exception) {

            if (isUniquenessViolation(exception)) {

                // Do not reveal whether the username, the email or the
                // identification number caused the conflict.
                throw new BusinessException(
                        ErrorCode.USER_ALREADY_EXISTS,
                        "A user with the same identifying information already exists",
                        exception);
            }

            throw exception;
        }
    }

    private static boolean isUniquenessViolation(
            DataIntegrityViolationException exception) {

        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {

            if (cause instanceof ConstraintViolationException violation) {

                var constraintName = violation.getConstraintName();

                return constraintName != null
                        && UNIQUE_CONSTRAINTS.contains(
                                constraintName.toLowerCase(Locale.ROOT));
            }
        }

        return false;
    }

}
