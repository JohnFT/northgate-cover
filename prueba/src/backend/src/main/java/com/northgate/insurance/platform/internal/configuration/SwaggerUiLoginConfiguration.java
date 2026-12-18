package com.northgate.insurance.platform.internal.configuration;

import java.io.IOException;
import java.io.InputStream;

import org.springdoc.core.properties.SwaggerUiConfigParameters;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexPageTransformer;
import org.springdoc.webmvc.ui.SwaggerIndexTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lets a developer sign in from Swagger UI with a username and password.
 *
 * <p>
 * Only active when Swagger UI is enabled ({@code SWAGGER_UI_ENABLED}). The
 * page fetches the CSRF cookie on load (and again after logout); springdoc's
 * {@code csrf} option copies it into {@code X-XSRF-TOKEN}. After a successful
 * {@code POST /api/auth/login} or {@code /api/auth/refresh}, the returned
 * access token is set as the {@value OpenApiConfiguration#BEARER_SCHEME}
 * authorization, in memory only ({@code persist-authorization: false}).
 * Security is unchanged: the server still checks CSRF and every token.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "springdoc.swagger-ui.enabled", havingValue = "true")
class SwaggerUiLoginConfiguration {

    static final String BOOTSTRAP_SCRIPT = """
            fetch('/api/auth/csrf', { credentials: 'same-origin' });
              window.ui = SwaggerUIBundle({""";

    static final String RESPONSE_INTERCEPTOR = """
            responseInterceptor: (response) => {
                        try {
                            const path = new URL(response.url, document.location.origin).pathname;
                            if (response.ok && (path === '/api/auth/login' || path === '/api/auth/refresh')) {
                                const body = typeof response.body === 'object' ? response.body : JSON.parse(response.text);
                                if (body && body.accessToken) {
                                    window.ui.preauthorizeApiKey('%s', body.accessToken);
                                }
                            }
                            if (path === '/api/auth/logout') {
                                fetch('/api/auth/csrf', { credentials: 'same-origin' });
                            }
                        } catch (ignored) {
                        }
                        return response;
                    },
                    presets: [""".formatted(OpenApiConfiguration.BEARER_SCHEME);

    @Bean
    SwaggerIndexTransformer indexPageTransformer(
            SwaggerUiConfigProperties swaggerUiConfig,
            SwaggerUiOAuthProperties swaggerUiOAuthProperties,
            SwaggerWelcomeCommon swaggerWelcomeCommon,
            ObjectMapperProvider objectMapperProvider) {

        return new SwaggerIndexPageTransformer(
                swaggerUiConfig,
                swaggerUiOAuthProperties,
                swaggerWelcomeCommon,
                objectMapperProvider) {

            @Override
            protected String defaultTransformations(
                    SwaggerUiConfigParameters parameters,
                    InputStream initializer) throws IOException {

                return super.defaultTransformations(parameters, initializer)
                        .replace("window.ui = SwaggerUIBundle({", BOOTSTRAP_SCRIPT)
                        .replace("presets: [", RESPONSE_INTERCEPTOR);
            }
        };
    }
}
