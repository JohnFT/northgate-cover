package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import com.northgate.insurance.identity.internal.adapter.in.security.CurrentSessionProvider;
import com.northgate.insurance.identity.internal.adapter.in.web.cookies.RefreshTokenCookieService;
import com.northgate.insurance.identity.internal.adapter.in.web.mappers.AuthenticationResponseMapper;
import com.northgate.insurance.identity.internal.application.ports.CurrentSessionProviderInterface;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthenticationCookieProperties.class)
public class AuthenticationWebConfiguration {

    AuthenticationWebConfiguration() {

    }

    @Bean
    RefreshTokenCookieService refreshTokenCookieService(
            AuthenticationCookieProperties properties,
            Clock clock) {

        return new RefreshTokenCookieService(
                properties,
                clock);
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository(
            AuthenticationCookieProperties properties) {

        var repository = CookieCsrfTokenRepository.withHttpOnlyFalse();

        repository.setCookieName("XSRF-TOKEN");

        repository.setHeaderName("X-XSRF-TOKEN");

        repository.setCookieCustomizer(cookie -> cookie

                .path("/")

                .secure(properties.secure())

                .sameSite("Strict"));

        return repository;
    }

    @Bean
    AuthenticationResponseMapper authenticationResponseMapper(
            Clock clock) {

        return new AuthenticationResponseMapper(clock);
    }

    @Bean
    public CurrentSessionProviderInterface currentSessionProvider() {
        return new CurrentSessionProvider();
    }
}