package com.northgate.insurance.identity.internal.adapter.out.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHasherInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

public class RefreshTokenHasher
        implements RefreshTokenHasherInterface {

    private static final String ALGORITHM = "SHA-256";

    @Override
    public RefreshTokenHash hash(RefreshToken refreshToken) {

        Objects.requireNonNull(refreshToken);

        try {

            var digest = MessageDigest.getInstance(ALGORITHM);

            var hashBytes = digest.digest(
                    refreshToken.value()
                            .getBytes(StandardCharsets.UTF_8));

            var hash = HexFormat.of()
                    .formatHex(hashBytes);

            return new RefreshTokenHash(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "Refresh token hashing algorithm is unavailable",
                    exception);
        }
    }
}