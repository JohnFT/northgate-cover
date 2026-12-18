package com.northgate.insurance.documentation;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.MessagingIntegrationTest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;

/**
 * Scenario F: the OpenAPI documents and Swagger UI, when enabled. With
 * {@code -Dnorthgate.openapi.export-dir=docs/api} (Gradle task
 * {@code exportOpenApi}) the verified documents are written to the repository.
 */
class OpenApiDocumentationTest extends MessagingIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void documentDescribesTheApiSecurityAndErrorsWithoutSecrets() throws Exception {

        var api = new ApiClient(mvc, json);
        var response = api.get(null, "/v3/api-docs");
        assertThat(response.getStatus()).isEqualTo(200);

        String raw = response.getContentAsString();
        JsonNode doc = json.readTree(raw);

        assertThat(doc.get("openapi").asString()).startsWith("3.");
        assertThat(doc.at("/info/title").asString()).isEqualTo("Northgate Cover API");
        assertThat(doc.at("/info/version").asString()).isEqualTo("1.0.0");
        assertThat(doc.at("/info/description").asString()).startsWith("Small Business Insurance Management API");
        assertThat(doc.at("/servers/0/url").asString()).isEqualTo("/");

        JsonNode bearer = doc.at("/components/securitySchemes/bearerAuth");
        assertThat(bearer.get("type").asString()).isEqualTo("http");
        assertThat(bearer.get("scheme").asString()).isEqualTo("bearer");
        assertThat(bearer.get("bearerFormat").asString()).isEqualTo("JWT");

        JsonNode paths = doc.get("paths");
        for (String path : List.of("/api/quotes", "/api/quotes/{id}", "/api/quotes/{id}/approve",
                "/api/quotes/{id}/reject", "/api/quotes/{id}/issue", "/api/policies", "/api/policies/{id}",
                "/api/policies/{id}/movements", "/api/policies/{id}/endorsements", "/api/policies/{id}/cancel",
                "/api/policies/{id}/cancellation/withdraw", "/api/auth/login", "/api/auth/refresh",
                "/api/auth/logout", "/api/auth/me", "/api/auth/csrf", "/api/auth/change-password",
                "/api/auth/temporary-password",
                "/api/operations/outbox", "/api/operations/outbox/failed",
                "/api/operations/outbox/{eventId}/replay", "/api/operations/projections/stalled",
                "/api/operations/projections/checkpoints/{aggregateId}",
                "/api/operations/projections/rebuild")) {
            assertThat(paths.has(path)).as(path).isTrue();
        }
        assertThat(paths.propertyNames()).allMatch(path -> path.startsWith("/api/"));

        // Commands: required Idempotency-Key, typed response bodies, Problem Details
        JsonNode createQuote = paths.at("/~1api~1quotes/post");
        assertThat(createQuote.get("parameters").valueStream()
                .anyMatch(p -> "Idempotency-Key".equals(p.path("name").asString())
                        && p.path("required").asBoolean())).isTrue();
        assertThat(createQuote.at("/responses/201/content/application~1json/schema/$ref").asString())
                .endsWith("/CreateQuoteResponse");
        assertThat(createQuote.at("/responses/409/$ref").asString()).isEqualTo("#/components/responses/Conflict");
        assertThat(createQuote.at("/security/0").has("bearerAuth")).isTrue();
        assertThat(doc.at("/components/schemas/ProblemDetail/properties").has("code")).isTrue();
        assertThat(doc.at("/components/schemas/ProblemDetail/properties").has("correlationId")).isTrue();

        // Queries expose the projected aggregate version
        assertThat(doc.at("/components/schemas/QuoteView/properties").has("projectedAggregateVersion")).isTrue();
        assertThat(doc.at("/components/schemas/PolicySummary/properties").has("projectedAggregateVersion"))
                .isTrue();

        // Response properties are always present (required); nullable ones say so
        var quoteView = doc.at("/components/schemas/QuoteView");
        assertThat(quoteView.get("required").valueStream().map(JsonNode::asString))
                .containsAll(quoteView.get("properties").propertyNames());
        assertThat(quoteView.at("/properties/reviewedAt/type").valueStream().map(JsonNode::asString))
                .contains("null");
        assertThat(quoteView.at("/properties/quoteId/type").asString()).isEqualTo("string");
        assertThat(doc.at("/components/schemas/PolicyDetails/properties/latestCancellation/oneOf/1/type")
                .asString()).isEqualTo("null");
        // Reached only through a nullable reference (oneOf): still required
        var cancellation = doc.at("/components/schemas/PolicyCancellation");
        assertThat(cancellation.get("required").valueStream().map(JsonNode::asString))
                .containsAll(cancellation.get("properties").propertyNames());
        assertThat(doc.at("/components/schemas/CreateQuoteRequest/required").size())
                .isLessThan(doc.at("/components/schemas/CreateQuoteRequest/properties").size());

        // Never published: refresh tokens, password hashes, payloads of outbox messages
        assertThat(doc.at("/components/schemas/LoginResponse/properties").has("refreshToken")).isFalse();
        assertThat(raw).doesNotContainIgnoringCase("passwordHash")
                .doesNotContainIgnoringCase("password_hash")
                .doesNotContainIgnoringCase("refreshToken\"");
        assertThat(doc.at("/components/schemas/OutboxMessageSummary/properties").has("payload")).isFalse();

        // Framework-injected arguments are not documented as parameters
        assertThat(doc.at("/components/schemas").has("CsrfToken")).isFalse();
        assertThat(paths.at("/~1api~1auth~1csrf/get/parameters").valueStream()
                .noneMatch(p -> "csrfToken".equals(p.path("name").asString()))).isTrue();

        // Login and refresh are not bearer-protected
        assertThat(paths.at("/~1api~1auth~1login/post").has("security")).isFalse();

        var yaml = api.get(null, "/v3/api-docs.yaml");
        assertThat(yaml.getStatus()).isEqualTo(200);
        assertThat(yaml.getContentAsString()).contains("title: Northgate Cover API");

        export(doc, yaml.getContentAsString());
    }

    @Test
    void swaggerUiIsServedWithoutPersistingAuthorizationAndApiStaysProtected() throws Exception {

        var api = new ApiClient(mvc, json);

        assertThat(api.get(null, "/swagger-ui/index.html").getStatus()).isEqualTo(200);
        assertThat(api.get(null, "/swagger-ui.html").getStatus()).isIn(200, 302);

        var config = api.get(null, "/v3/api-docs/swagger-config");
        assertThat(config.getStatus()).isEqualTo(200);
        JsonNode swaggerConfig = api.read(config);
        assertThat(swaggerConfig.path("persistAuthorization").asBoolean(false)).isFalse();
        assertThat(swaggerConfig.path("operationsSorter").asString()).isEqualTo("method");
        assertThat(swaggerConfig.path("tagsSorter").asString()).isEqualTo("alpha");

        // Sign-in from Swagger UI: CSRF cookie fetched and copied into the
        // header, access token from login/refresh set as bearer authorization
        var initializer = api.get(null, "/swagger-ui/swagger-initializer.js");
        assertThat(initializer.getStatus()).isEqualTo(200);
        assertThat(initializer.getContentAsString())
                .contains("fetch('/api/auth/csrf'")
                .contains("requestInterceptor")
                .contains("X-XSRF-TOKEN")
                .contains("responseInterceptor")
                .contains("preauthorizeApiKey('bearerAuth', body.accessToken)");

        // Documentation access never opens the API itself
        assertThat(api.get(null, "/api/quotes").getStatus()).isEqualTo(401);
        assertThat(api.get(null, "/v3/api-docs/../../api/quotes").getStatus()).isNotEqualTo(200);
    }

    private void export(JsonNode doc, String yaml) throws Exception {

        String directory = System.getProperty("northgate.openapi.export-dir");
        if (directory == null || directory.isBlank()) {
            return;
        }

        Path target = Path.of(directory);
        Files.createDirectories(target);
        Files.writeString(target.resolve("openapi.json"),
                json.writer().with(SerializationFeature.INDENT_OUTPUT).writeValueAsString(doc) + "\n");
        Files.writeString(target.resolve("openapi.yaml"), yaml.endsWith("\n") ? yaml : yaml + "\n");
    }
}
