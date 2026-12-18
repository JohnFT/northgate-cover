package com.northgate.insurance.identity.internal.adapter.out.persistence.mappers;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.UserCredentialsEntity;
import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.user.api.models.UserId;

public class UserCredentialsMapper {

    public UserCredentials toDomain(UserCredentialsEntity entity) {
        return UserCredentials.rehydrate(
                new UserId(entity.getUserId()),
                PasswordHash.of(entity.getPasswordHash()),
                entity.getRoles(),
                entity.getFailedAttempts(),
                entity.getLockedUntil(),
                entity.getPasswordChangedAt(),
                entity.getTemporaryPasswordHash() == null
                        ? null
                        : PasswordHash.of(entity.getTemporaryPasswordHash()),
                entity.getTemporaryPasswordExpiresAt(),
                entity.isPasswordChangeRequired(),
                entity.getCreatedAt(),
                entity.getVersion());
    }

    public UserCredentialsEntity toEntity(
            UserCredentials credentials) {
        return new UserCredentialsEntity(
                credentials.getUserId().value(),
                credentials.getPasswordHash().value(),
                credentials.getRoles(),
                credentials.getFailedAttempts(),
                credentials.getLockedUntil(),
                credentials.getPasswordChangedAt(),
                temporaryPasswordHash(credentials),
                credentials.getTemporaryPasswordExpiresAt(),
                credentials.isPasswordChangeRequired(),
                credentials.getCreatedAt(),
                credentials.getVersion());
    }

    public void updateEntity(
            UserCredentials credentials,
            UserCredentialsEntity entity) {
        if (!entity.getUserId().equals(
                credentials.getUserId().value())) {
            throw new IllegalArgumentException(
                    "User identifiers do not match");
        }

        entity.update(
                credentials.getPasswordHash().value(),
                credentials.getRoles(),
                credentials.getFailedAttempts(),
                credentials.getLockedUntil(),
                credentials.getPasswordChangedAt(),
                temporaryPasswordHash(credentials),
                credentials.getTemporaryPasswordExpiresAt(),
                credentials.isPasswordChangeRequired(),
                credentials.getVersion());
    }

    private static String temporaryPasswordHash(UserCredentials credentials) {
        var hash = credentials.getTemporaryPasswordHash();

        return hash == null ? null : hash.value();
    }

}