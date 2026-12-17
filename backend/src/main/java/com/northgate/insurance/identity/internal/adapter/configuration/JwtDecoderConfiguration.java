package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.internal.adapter.in.security.jwt.converters.NorthgateJwtAuthenticationConverter;
import com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators.JwtAudienceValidator;
import com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators.JwtRequiredClaimsValidator;
import com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators.JwtTokenTypeValidator;
import com.northgate.insurance.identity.internal.adapter.out.security.RsaKeyProvider;
import com.northgate.insurance.identity.internal.application.services.SessionValidationService;

@Configuration(proxyBeanMethods = false)
public class JwtDecoderConfiguration {

    @Bean
    JwtDecoder jwtDecoder(
            RsaKeyProvider rsaKeyProvider,
            IdentityProperties properties,
            Clock clock) {

        var jwtProperties = properties.jwt();

        var decoder = NimbusJwtDecoder
                .withPublicKey(rsaKeyProvider.getPublicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .validateType(false)
                .build();

        var timestampValidator = new JwtTimestampValidator(
                jwtProperties.clockSkew());

        timestampValidator.setClock(clock);

        var issuerValidator = new JwtIssuerValidator(
                jwtProperties.issuer());

        var audienceValidator = new JwtAudienceValidator(
                jwtProperties.audience());

        var requiredClaimsValidator = new JwtRequiredClaimsValidator(
                clock,
                jwtProperties.accessTokenTtl(),
                jwtProperties.clockSkew());

        var tokenTypeValidator = new JwtTokenTypeValidator(
                rsaKeyProvider.getKeyId());

        var validators = new DelegatingOAuth2TokenValidator<Jwt>(
                timestampValidator,
                issuerValidator,
                audienceValidator,
                requiredClaimsValidator,
                tokenTypeValidator);

        decoder.setJwtValidator(validators);

        return decoder;
    }

    @Bean
    NorthgateJwtAuthenticationConverter jwtAuthenticationConverter(
            SessionValidationService sessionValidationService,
            AuthorizationServiceInterface authorizationService) {

        return new NorthgateJwtAuthenticationConverter(
                sessionValidationService,
                authorizationService);
    }
}