package com.northgate.insurance.identity.internal.adapter.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import com.northgate.insurance.identity.internal.adapter.configuration.providers.AuthenticationPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.configuration.providers.PasswordPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.out.security.PasswordEncoderAdapter;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IdentityProperties.class)
public class IdentityConfiguration {

    @Bean
    public AuthenticationPolicyProviderInterface authenticationPolicyProvider(
            IdentityProperties properties) {

        return new AuthenticationPolicyProvider(
                properties.authentication().toDomain());
    }

    @Bean
    public PasswordPolicyProviderInterface passwordPolicyProvider(
            IdentityProperties properties) {

        return new PasswordPolicyProvider(
                properties.password().toDomain());
    }

    @Bean
    public PasswordEncoderInterface passwordEncoder(
            IdentityProperties properties) {
        var hashing = properties.hashing();

        var encoder = new Argon2PasswordEncoder(
                hashing.saltLength(),
                hashing.hashLength(),
                hashing.parallelism(),
                hashing.memory(),
                hashing.iterations());

        return new PasswordEncoderAdapter(encoder);
    }
}