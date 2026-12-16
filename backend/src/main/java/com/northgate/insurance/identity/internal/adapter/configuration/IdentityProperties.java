package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.northgate.insurance.identity.internal.domain.valueobjects.AuthenticationPolicy;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordPolicy;

@ConfigurationProperties(prefix = "northgate.identity")
public record IdentityProperties(
        Authentication authentication,
        Password password,
        Hashing hashing) {

    public IdentityProperties {
        Objects.requireNonNull(
                authentication,
                "Authentication configuration is required");

        Objects.requireNonNull(
                password,
                "Password configuration is required");

        Objects.requireNonNull(
                hashing,
                "Hashing configuration is required");
    }

    public record Authentication(
            int maxFailedAttempts,
            Duration lockDuration) {

        public AuthenticationPolicy toDomain() {
            return new AuthenticationPolicy(
                    maxFailedAttempts,
                    lockDuration);
        }
    }

    public record Password(
            int minimumLength,
            int maximumLength) {

        public PasswordPolicy toDomain() {
            return new PasswordPolicy(
                    minimumLength,
                    maximumLength);
        }
    }

    public record Hashing(
            int saltLength,
            int hashLength,
            int parallelism,
            int memory,
            int iterations) {

        public Hashing {
            if (saltLength < 16) {
                throw new IllegalArgumentException(
                        "Salt length must be at least 16 bytes");
            }

            if (hashLength < 32) {
                throw new IllegalArgumentException(
                        "Hash length must be at least 32 bytes");
            }

            if (parallelism < 1) {
                throw new IllegalArgumentException(
                        "Parallelism must be positive");
            }

            if (memory < 19456 || memory < 8L * parallelism) {
                throw new IllegalArgumentException(
                        "Invalid Argon2 memory configuration");
            }

            if (iterations < 2) {
                throw new IllegalArgumentException(
                        "Iterations must be at least 2");
            }
        }
    }
}