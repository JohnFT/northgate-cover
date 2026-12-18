package com.northgate.insurance.identity.internal.adapter.out.security;

import java.security.SecureRandom;
import java.util.Base64;

import com.northgate.insurance.identity.internal.application.models.RefreshToken;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenGeneratorInterface;

public class RefreshTokenGenerator
        implements RefreshTokenGeneratorInterface {

    private final SecureRandom secureRandom;

    private final int tokenSize;

    public RefreshTokenGenerator(int tokenSize) {

        if (tokenSize < 32 || tokenSize > 64) {

            throw new IllegalArgumentException(
                    "Refresh token size must be between 32 and 64 bytes");
        }

        this.tokenSize = tokenSize;
        this.secureRandom = new SecureRandom();
    }

    @Override
    public RefreshToken generate() {

        byte[] randomBytes = new byte[tokenSize];

        secureRandom.nextBytes(randomBytes);

        var token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        return new RefreshToken(token);
    }
}