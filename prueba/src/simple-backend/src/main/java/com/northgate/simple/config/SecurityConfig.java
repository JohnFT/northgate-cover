package com.northgate.simple.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.northgate.simple.identity.common.service.RolePermissionService;
import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.shared.exception.ErrorMarshaller;
import com.northgate.simple.shared.exception.ErrorResponseWriter;

/**
 * Bearer JWT (HS256) for the API; the refresh token travels in a cookie, so
 * login, refresh and logout also need the XSRF-TOKEN cookie echoed in
 * X-XSRF-TOKEN, like the main backend. Authorities: ROLE_* plus the role's permissions.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final Set<String> COOKIE_ENDPOINTS = Set.of("/api/auth/login", "/api/auth/refresh",
            "/api/auth/logout");

    @Bean
    SecurityFilterChain api(HttpSecurity http, ErrorResponseWriter errors, Clock clock) throws Exception {
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(cookieEndpoints()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, COOKIE_ENDPOINTS.toArray(String[]::new)).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        // Exposed only when listed in MANAGEMENT_ENDPOINTS; the port is never public.
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/prometheus").permitAll()
                        // Authenticated by X-Service-Key (the BFF), checked by the task.
                        .requestMatchers(HttpMethod.POST, "/api/auth/temporary-password").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error")
                        .permitAll()
                        // Checked before the body is read, so others get 403 rather than a validation error.
                        .requestMatchers("/api/users/**").hasAuthority("USER_CREATE")
                        .requestMatchers("/api/roles").hasAuthority("ROLE_ASSIGN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(SecurityConfig::authentication))
                        .authenticationEntryPoint((req, res, ex) -> errors.write(ErrorMarshaller.toResponse(401,
                                "UNAUTHORIZED", "Authentication is required", req, clock.instant()), res)))
                .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) -> errors.write(ex instanceof CsrfException
                        ? ErrorMarshaller.toResponse(403, "CSRF_TOKEN_INVALID", "Missing or invalid CSRF token", req,
                                clock.instant())
                        : ErrorMarshaller.toResponse(403, "FORBIDDEN", "You are not allowed to do this", req,
                                clock.instant()),
                        res)));
        return http.build();
    }

    private static RequestMatcher cookieEndpoints() {
        var matchers = COOKIE_ENDPOINTS.stream()
                .map(path -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path))
                .toList();
        return request -> matchers.stream().anyMatch(m -> m.matches(request));
    }

    private static AbstractAuthenticationToken authentication(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList(TokenService.ROLES);
        roles = roles == null ? List.of() : roles;
        var authorities = new ArrayList<SimpleGrantedAuthority>();
        roles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        RolePermissionService.permissions(roles).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    @Bean
    SecretKey jwtKey(SimpleProperties properties) {
        String secret = properties.jwt().secret();
        byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "SIMPLE_JWT_SECRET must be set, at least 32 bytes (openssl rand -base64 48)");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    /** Only access tokens authenticate API calls; refresh tokens are read by TokenService. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        var decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(),
                token -> TokenService.ACCESS.equals(token.getClaimAsString(TokenService.TYPE))
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }

    /** Argon2 like the main backend; matching reads the parameters stored in each hash. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }
}
