package com.northgate.insurance.identity.internal.adapter.configuration;

import java.util.Set;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.northgate.insurance.identity.internal.adapter.in.security.AccessDeniedHandler;
import com.northgate.insurance.identity.internal.adapter.in.security.AuthenticationEntryPoint;
import com.northgate.insurance.identity.internal.adapter.in.security.PasswordChangeRequiredFilter;
import com.northgate.insurance.identity.internal.adapter.in.security.csrf.SpaCsrfTokenRequestHandler;
import com.northgate.insurance.identity.internal.adapter.in.security.jwt.converters.NorthgateJwtAuthenticationConverter;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

        private static final Set<String> CSRF_PROTECTED_ENDPOINTS = Set.of(
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/logout");

        @Bean
        SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        JwtDecoder jwtDecoder,
                        NorthgateJwtAuthenticationConverter jwtAuthenticationConverter,
                        AuthenticationEntryPoint authenticationEntryPoint,
                        AccessDeniedHandler accessDeniedHandler,
                        CsrfTokenRepository csrfTokenRepository,
                        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
                        throws Exception {

                return http
                                .csrf(csrf -> csrf

                                                .csrfTokenRepository(
                                                                csrfTokenRepository)

                                                .csrfTokenRequestHandler(
                                                                new SpaCsrfTokenRequestHandler())

                                                .requireCsrfProtectionMatcher(
                                                                authenticationCsrfMatcher()))
                                .formLogin(AbstractHttpConfigurer::disable)

                                .httpBasic(AbstractHttpConfigurer::disable)

                                .logout(AbstractHttpConfigurer::disable)

                                .requestCache(AbstractHttpConfigurer::disable)

                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(
                                                                SessionCreationPolicy.STATELESS))

                                .exceptionHandling(exception -> exception
                                                .authenticationEntryPoint(
                                                                authenticationEntryPoint)
                                                .accessDeniedHandler(
                                                                accessDeniedHandler))

                                .authorizeHttpRequests(authorize -> authorize

                                                .requestMatchers(
                                                                "/actuator/health",
                                                                "/actuator/health/liveness",
                                                                "/actuator/health/readiness",
                                                                // Exposed only when listed in MANAGEMENT_ENDPOINTS; the port is never public.
                                                                "/actuator/prometheus")
                                                .permitAll()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/api/auth/csrf")
                                                .permitAll()

                                                // API documentation (Phase 6.24). Read-only and served only
                                                // when OPENAPI_ENABLED / SWAGGER_UI_ENABLED are true; otherwise
                                                // these paths do not exist (404). The documented API itself
                                                // still requires a bearer token.
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/v3/api-docs",
                                                                "/v3/api-docs.yaml",
                                                                "/v3/api-docs/swagger-config",
                                                                "/swagger-ui.html",
                                                                "/swagger-ui/**")
                                                .permitAll()
                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/auth/login",
                                                                "/api/auth/refresh",
                                                                "/api/auth/logout")
                                                .permitAll()

                                                // Called by the BFF only; the controller checks
                                                // the X-Service-Key shared secret.
                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/api/auth/temporary-password")
                                                .permitAll()

                                                .requestMatchers("/api/**")
                                                .authenticated()

                                                .anyRequest()
                                                .denyAll())

                                .oauth2ResourceServer(oauth2 -> oauth2

                                                .withObjectPostProcessor(
                                                                internalFailuresAsServerErrors(
                                                                                authenticationEntryPoint))

                                                .jwt(jwt -> jwt
                                                                .decoder(jwtDecoder)
                                                                .jwtAuthenticationConverter(
                                                                                jwtAuthenticationConverter))

                                                .authenticationEntryPoint(
                                                                authenticationEntryPoint)

                                                .accessDeniedHandler(
                                                                accessDeniedHandler))

                                .addFilterAfter(
                                                new PasswordChangeRequiredFilter(exceptionResolver),
                                                BearerTokenAuthenticationFilter.class)

                                .build();
        }

        /**
         * By default the bearer token filter rethrows
         * {@code AuthenticationServiceException}, which escapes the filter
         * chain, bypasses the RFC 9457 handler and is rendered by the container
         * error dispatch (subject to the deny-all rule). Routing it to the
         * entry point instead reports it through the global handler as a
         * sanitized server error, distinct from invalid credentials.
         */
        private static ObjectPostProcessor<BearerTokenAuthenticationFilter> internalFailuresAsServerErrors(
                        AuthenticationEntryPoint authenticationEntryPoint) {

                return new ObjectPostProcessor<>() {

                        @Override
                        public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {

                                var failureHandler = new AuthenticationEntryPointFailureHandler(
                                                authenticationEntryPoint);

                                failureHandler.setRethrowAuthenticationServiceException(false);

                                filter.setAuthenticationFailureHandler(failureHandler);

                                return filter;
                        }
                };
        }

        @Bean
        AuthenticationEntryPoint authenticationEntryPoint(
                        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {

                return new AuthenticationEntryPoint(
                                exceptionResolver);
        }

        @Bean
        AccessDeniedHandler accessDeniedHandler(
                        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {

                return new AccessDeniedHandler(
                                exceptionResolver);
        }

        /**
         * CSRF applies only to the cookie-based endpoints (login, refresh,
         * logout) and only to unsafe methods. Matching uses the
         * application-relative request path (PathPatternRequestMatcher), so the
         * protection holds whatever the servlet mapping or context path is.
         * Bearer-authenticated endpoints are stateless and need no CSRF token.
         */
        private RequestMatcher authenticationCsrfMatcher() {

                var safeMethods = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

                var endpoints = CSRF_PROTECTED_ENDPOINTS.stream()
                                .map(path -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(path))
                                .toList();

                return request -> !safeMethods.contains(request.getMethod())
                                && endpoints.stream().anyMatch(matcher -> matcher.matches(request));
        }
}