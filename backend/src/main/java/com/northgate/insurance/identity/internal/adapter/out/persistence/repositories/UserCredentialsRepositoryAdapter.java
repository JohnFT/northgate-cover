package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.util.Objects;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.UserCredentialsMapper;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.user.api.models.UserId;

public class UserCredentialsRepositoryAdapter
        implements UserCredentialsRepositoryInterface {

    private final UserCredentialsJpaRepository repository;
    private final UserCredentialsMapper mapper;

    public UserCredentialsRepositoryAdapter(
            UserCredentialsJpaRepository repository,
            UserCredentialsMapper mapper) {

        this.repository = Objects.requireNonNull(repository);
        this.mapper = Objects.requireNonNull(mapper);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserCredentials> findById(UserId userId) {
        return repository.findById(userId.value())
                .map(mapper::toDomain);
    }

    @Override
    public boolean existsById(UserId userId) {
        return repository.existsById(userId.value());
    }

    @Override
    @Transactional
    public void save(UserCredentials credentials) {

        var existing = repository.findById(
                credentials.getUserId().value());

        if (existing.isEmpty()) {
            repository.save(mapper.toEntity(credentials));
            return;
        }

        var entity = existing.get();

        if (entity.getVersion() != credentials.getOriginalVersion()) {

            throw new ConcurrentModificationException(
                    "UserCredentials",
                    credentials.getUserId().toString());
        }

        mapper.updateEntity(credentials, entity);
    }
}