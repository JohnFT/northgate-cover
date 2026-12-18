package com.northgate.insurance.identity.internal.application.ports;

import java.util.Optional;

import com.northgate.insurance.identity.internal.domain.valueobjects.ConsumedRefreshToken;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

public interface RefreshTokenHistoryRepositoryInterface {

    Optional<ConsumedRefreshToken> findByTokenHash(
            RefreshTokenHash tokenHash);

    boolean existsByTokenHash(
            RefreshTokenHash tokenHash);

    void append(ConsumedRefreshToken consumedRefreshToken);
}