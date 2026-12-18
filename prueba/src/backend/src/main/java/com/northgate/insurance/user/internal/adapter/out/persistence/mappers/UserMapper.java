package com.northgate.insurance.user.internal.adapter.out.persistence.mappers;

import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.adapter.out.persistence.entities.UserEntity;
import com.northgate.insurance.user.internal.domain.aggregates.User;

public class UserMapper {

    public User toDomain(UserEntity entity) {
        return User.rehydrate(
                new UserId(entity.getId()),
                entity.getUsername(),
                entity.getEmail(),
                entity.getFirstName(),
                entity.getLastName(),
                entity.getIdType(),
                entity.getIdNumber(),
                entity.getCreatedAt(),
                entity.getStatus(),
                entity.getVersion());
    }

    public UserEntity toEntity(User user) {
        return new UserEntity(
                user.getId().value(),
                user.getUsername(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getIdType(),
                user.getIdNumber(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getVersion());
    }

    public void updateEntity(
            User user,
            UserEntity entity) {
        if (!entity.getId().equals(user.getId().value())) {
            throw new IllegalArgumentException(
                    "User identifiers do not match");
        }

        entity.update(
                user.getFirstName(),
                user.getLastName(),
                user.getStatus(),
                user.getVersion());
    }
}