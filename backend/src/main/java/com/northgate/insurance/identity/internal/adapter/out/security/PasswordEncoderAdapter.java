package com.northgate.insurance.identity.internal.adapter.out.security;

import java.util.Objects;

import org.springframework.security.crypto.password.PasswordEncoder;

import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;

public class PasswordEncoderAdapter implements PasswordEncoderInterface {

    private final PasswordEncoder encoder;

    public PasswordEncoderAdapter(
            PasswordEncoder encoder) {
        this.encoder = Objects.requireNonNull(encoder);
    }

    @Override
    public PasswordHash encode(String rawPassword) {
        Objects.requireNonNull(rawPassword);

        return PasswordHash.of(
                this.encoder.encode(rawPassword));
    }

    @Override
    public boolean matches(String rawPassword, PasswordHash passwordHash) {
        Objects.requireNonNull(rawPassword);
        Objects.requireNonNull(passwordHash);

        return this.encoder.matches(
                rawPassword,
                passwordHash.value());
    }

    @Override
    public boolean needsUpgrade(PasswordHash passwordHash) {
        Objects.requireNonNull(passwordHash);

        return this.encoder.upgradeEncoding(
                passwordHash.value());
    }

}
