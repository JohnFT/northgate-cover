package com.northgate.insurance.platform.internal.configuration;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.media.UUIDSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;

/**
 * OpenAPI 3 description of the Northgate Cover API (Phase 6.24).
 *
 * <p>
 * Documentation only: these beans never change security. The documents and
 * Swagger UI are disabled by default ({@code OPENAPI_ENABLED},
 * {@code SWAGGER_UI_ENABLED}). Access tokens are entered in Swagger UI per
 * session and never persisted ({@code persist-authorization: false}).
 * Refresh tokens live only in an HttpOnly cookie and never appear here.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {

    public static final String BEARER_SCHEME = "bearerAuth";

    public static final String PROBLEM_SCHEMA = "ProblemDetail";

    public static final String IDEMPOTENCY_KEY_PARAMETER = "IdempotencyKey";

    public static final String CORRELATION_ID_PARAMETER = "CorrelationId";

    private static final String PROBLEM_JSON = "application/problem+json";

    @Bean
    OpenAPI northgateOpenApi() {

        return new OpenAPI()
                // Same-origin relative server: no host names in the published
                // document; Swagger UI calls the instance that serves it.
                .servers(List.of(new Server().url("/").description("Same origin")))
                .info(new Info()
                        .title("Northgate Cover API")
                        .version("1.0.0")
                        .description("""
                                Small Business Insurance Management API

                                * **Authentication**: `POST /api/auth/login` returns a short-lived access token \
                                (send it as `Authorization: Bearer <token>`) and sets the refresh token in an \
                                HttpOnly cookie that JavaScript never reads. Login, refresh and logout require \
                                the CSRF token from `GET /api/auth/csrf` (header `X-XSRF-TOKEN`).
                                * **Idempotency**: every state-changing business command requires an \
                                `Idempotency-Key` header (UUID v4). Retrying with the same key and request \
                                returns the original response with `Idempotency-Replayed: true`.
                                * **Errors**: RFC 9457 Problem Details with a stable `code`, `correlationId` and \
                                `timestamp`.
                                * **Consistency**: query endpoints read an eventually consistent CQRS read \
                                model. Compare `projectedAggregateVersion` with the `aggregateVersion` a command \
                                returned.
                                * **Money**: decimal JSON numbers plus an ISO 4217 currency, never binary \
                                floating point."""))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token from POST /api/auth/login or /api/auth/refresh"))
                        .addSchemas(PROBLEM_SCHEMA, problemSchema())
                        .addParameters(IDEMPOTENCY_KEY_PARAMETER, new HeaderParameter()
                                .name("Idempotency-Key")
                                .required(true)
                                .description("Client-generated UUID v4, reused unchanged on every retry of the "
                                        + "same command. Reusing it with a different request returns 409 IDEMPOTENCY_CONFLICT.")
                                .schema(new UUIDSchema()))
                        .addParameters(CORRELATION_ID_PARAMETER, new HeaderParameter()
                                .name("X-Correlation-ID")
                                .required(false)
                                .description("Optional request correlation id (generated when absent, echoed "
                                        + "in the response and in Problem Details)")
                                .schema(new StringSchema().maxLength(128)))
                        .addHeaders("X-Correlation-ID", new Header()
                                .description("Correlation id of the request")
                                .schema(new StringSchema()))
                        .addHeaders("Idempotency-Replayed", new Header()
                                .description("Present with value true when the response is a stored replay")
                                .schema(new StringSchema()._enum(List.of("true"))))
                        .addResponses("BadRequest", problem("Invalid request: VALIDATION_ERROR (with field "
                                + "errors), INVALID_REQUEST (for example a missing or non-UUID-v4 "
                                + "Idempotency-Key) or a domain validation code"))
                        .addResponses("Unauthorized", problem("Missing, invalid or expired access token"))
                        .addResponses("Forbidden", problem("Authenticated but lacking the required permission"))
                        .addResponses("NotFound", problem("Resource not found (or not projected yet)"))
                        .addResponses("Conflict", problem("Conflict with the current state: a business rule "
                                + "code, CONCURRENT_MODIFICATION, or IDEMPOTENCY_CONFLICT (key reused with a "
                                + "different request)")))
                .tags(List.of(
                        new Tag().name("Authentication").description("Login, token refresh, logout, profile"),
                        new Tag().name("Quotations").description("Quote creation, review and queries"),
                        new Tag().name("Policies").description("Issuance, endorsements, cancellation, queries"),
                        new Tag().name("Outbox Operations").description("Administrator: integration event "
                                + "publication status and audited replay"),
                        new Tag().name("Projection Operations").description("Administrator: read model "
                                + "monitoring and rebuild")));
    }

    /**
     * Adds the correlation header to every operation and the idempotency key
     * header documentation to operations that declare it.
     */
    @Bean
    OpenApiCustomizer northgateHeadersCustomizer() {

        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }

            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {

                boolean declaresCorrelation = operation.getParameters() != null && operation.getParameters()
                        .stream()
                        .anyMatch(parameter -> "X-Correlation-ID".equalsIgnoreCase(parameter.getName()));

                if (!declaresCorrelation) {
                    operation.addParametersItem(new Parameter()
                            .$ref("#/components/parameters/" + CORRELATION_ID_PARAMETER));
                }

                if (operation.getResponses() != null) {
                    operation.getResponses().values().stream()
                            .filter(response -> response.get$ref() == null)
                            .forEach(response -> response.addHeaderObject("X-Correlation-ID",
                                    new Header().$ref("#/components/headers/X-Correlation-ID")));
                }
            }));
        };
    }

    /**
     * Marks every property of a response body schema as required. Jackson
     * writes null fields, so every property is always present; the ones that
     * may be null say so with {@code @Schema(nullable = true)}. Generated
     * clients then get exact types instead of all-optional ones. Request
     * schemas keep the required list their validation declares.
     */
    @Bean
    OpenApiCustomizer northgateResponseRequiredCustomizer() {

        return openApi -> {
            if (openApi.getPaths() == null || openApi.getComponents() == null
                    || openApi.getComponents().getSchemas() == null) {
                return;
            }

            Set<String> visited = new HashSet<>();
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                if (operation.getResponses() == null) {
                    return;
                }
                operation.getResponses().values().stream()
                        .filter(response -> response.getContent() != null)
                        .flatMap(response -> response.getContent().values().stream())
                        .forEach(media -> requireProperties(media.getSchema(), openApi, visited));
            }));
        };
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void requireProperties(Schema schema, OpenAPI openApi, Set<String> visited) {

        if (schema == null) {
            return;
        }
        if (schema.get$ref() != null) {
            String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
            if (!PROBLEM_SCHEMA.equals(name) && visited.add(name)) {
                requireProperties(openApi.getComponents().getSchemas().get(name), openApi, visited);
            }
            return;
        }
        requireProperties(schema.getItems(), openApi, visited);
        if (schema.getOneOf() != null) {
            ((List<Schema>) schema.getOneOf()).forEach(member -> requireProperties(member, openApi, visited));
        }
        if (schema.getProperties() != null) {
            Map<String, Schema> properties = schema.getProperties();
            properties.replaceAll((name, property) -> nullableReference(property));
            schema.setRequired(List.copyOf(properties.keySet()));
            properties.values().forEach(property -> requireProperties(property, openApi, visited));
        }
    }

    /**
     * springdoc writes a nullable reference as {@code $ref} next to
     * {@code type: null}, which no object matches. OpenAPI 3.1 spells it
     * {@code oneOf: [$ref, {type: null}]}.
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static Schema nullableReference(Schema property) {

        boolean nullable = "null".equals(property.getType())
                || (property.getTypes() != null && property.getTypes().contains("null"));
        if (property.get$ref() == null || !nullable) {
            return property;
        }
        return new JsonSchema()
                .description(property.getDescription())
                .oneOf(List.of(new JsonSchema().$ref(property.get$ref()), new JsonSchema().types(Set.of("null"))));
    }

    private static ApiResponse problem(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(PROBLEM_JSON,
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM_SCHEMA))));
    }

    @SuppressWarnings("rawtypes")
    private static Schema problemSchema() {

        Map<String, Schema> properties = new java.util.LinkedHashMap<>();
        properties.put("type", new StringSchema().format("uri").example("urn:northgate:error:quote-not-found"));
        properties.put("title", new StringSchema().example("Not Found"));
        properties.put("status", new IntegerSchema().example(404));
        properties.put("detail", new StringSchema().example("Quote ... is not available in the read model"));
        properties.put("instance", new StringSchema().format("uri").example("/api/quotes/3f1d8f9c-..."));
        properties.put("code", new StringSchema().description("Stable machine-readable error code; branch on "
                + "this, never on detail").example("QUOTE_NOT_FOUND"));
        properties.put("correlationId", new StringSchema().example("8d0f4c3a-2b1e-4c5d-9e8f-7a6b5c4d3e2f"));
        properties.put("timestamp", new StringSchema().format("date-time"));
        properties.put("metadata", new ObjectSchema().description("Allow-listed, non-sensitive details")
                .additionalProperties(true));
        properties.put("errors", new ArraySchema().description("Field validation errors (VALIDATION_ERROR)")
                .items(new ObjectSchema()
                        .addProperty("field", new StringSchema().example("reason"))
                        .addProperty("message", new StringSchema().example("must not be blank"))));

        return new ObjectSchema()
                .description("RFC 9457 Problem Details")
                .properties(properties)
                .required(List.of("type", "title", "status", "code", "correlationId", "timestamp"));
    }
}
