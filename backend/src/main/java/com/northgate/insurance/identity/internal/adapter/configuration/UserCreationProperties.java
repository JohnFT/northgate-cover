package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Users created by an administrator.
 *
 * @param initialPasswordTtl how long the identification number signs a new
 *                           user in (then only "forgot password" helps);
 *                           default 72 hours, between 1 hour and 30 days
 */
@ConfigurationProperties(prefix = "northgate.identity.user-creation")
public record UserCreationProperties(Duration initialPasswordTtl) {

    public UserCreationProperties {

        if (initialPasswordTtl == null) {
            initialPasswordTtl = Duration.ofHours(72);
        }

        if (initialPasswordTtl.compareTo(Duration.ofHours(1)) < 0
                || initialPasswordTtl.compareTo(Duration.ofDays(30)) > 0) {
            throw new IllegalArgumentException(
                    "Initial password TTL must be between 1 hour and 30 days");
        }
    }
}
