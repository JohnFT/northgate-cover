package com.northgate.insurance.identity.internal.adapter.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.AssertTrue;

@ConfigurationProperties(prefix = "northgate.identity.bootstrap")
@Validated
public record AdministratorBootstrapProperties(

        boolean enabled,

        String username,

        /** Optional: the administrator can also sign in with it. */
        String email,

        String password,

        String firstName,

        String lastName,

        String idNumber

) {

    @AssertTrue(message = "Administrator bootstrap configuration is incomplete")
    public boolean isConfigurationValid() {

        if (!enabled) {
            return true;
        }

        return hasText(username)
                && hasText(password)
                && hasText(firstName)
                && hasText(lastName)
                && hasText(idNumber);
    }

    private static boolean hasText(String value) {

        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {

        return "AdministratorBootstrapProperties[enabled="
                + enabled
                + ", credentials=PROTECTED]";
    }
}