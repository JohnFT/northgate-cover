package com.northgate.insurance.user.internal.adapter.out.persistence.repositories;

import java.util.Objects;
import java.util.Optional;

import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserJpaRepository;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.adapter.out.persistence.mappers.UserMapper;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.domain.aggregates.User;

import jakarta.transaction.Transactional;

public class UserRepositoryAdapter implements UserRepositoryInterface {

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
            repository.save(mapper.toEntity(user));
            return;
        }

        var entity = existing.get();

        if (entity.getVersion() != user.getOriginalVersion()) {
            throw new ConcurrentModificationException(
                    "User",
                    user.getId().toString());
        }

        mapper.updateEntity(user, entity);
    }

}
