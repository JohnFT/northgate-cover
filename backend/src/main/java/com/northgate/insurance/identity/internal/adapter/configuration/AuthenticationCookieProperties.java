package com.northgate.insurance.identity.internal.adapter.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@Validated
@ConfigurationProperties(prefix = "northgate.identity.cookie")
public record AuthenticationCookieProperties(

        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]+") String name,

        @NotNull Boolean secure,

        @NotBlank @Pattern(regexp = "Strict|Lax|None") String sameSite,

        @NotBlank @Pattern(regexp = "/api/auth") String path

) {

    public AuthenticationCookieProperties {

        if ("None".equals(sameSite)
                && !Boolean.TRUE.equals(secure)) {

            throw new IllegalArgumentException(
                    "SameSite=None requires Secure cookies");
        }
    }
}