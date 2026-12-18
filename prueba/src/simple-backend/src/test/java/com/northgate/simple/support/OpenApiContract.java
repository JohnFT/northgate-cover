package com.northgate.simple.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a JSON answer against a schema of the main backend's OpenAPI
 * (prueba/src/backend/docs/api/openapi.json): no missing required field, no
 * field the main backend does not have, recursively. This is what lets the BFF
 * call either backend.
 */
public final class OpenApiContract {

    private static final Path SPEC = Path.of("../backend/docs/api/openapi.json");
    private static final JsonNode SCHEMAS;

    static {
        try {
            SCHEMAS = JsonMapper.builder().build().readTree(Files.readString(SPEC)).get("components").get("schemas");
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read " + SPEC.toAbsolutePath(), e);
        }
    }

    private OpenApiContract() {
    }

    public static void assertMatches(JsonNode value, String schema) {
        check(value, ref(schema), schema);
    }

    /** A JSON array whose items match the schema. */
    public static void assertArrayOf(JsonNode value, String schema) {
        assertThat(value.isArray()).as("array of %s", schema).isTrue();
        value.forEach(item -> check(item, ref(schema), schema + "[]"));
    }

    private static JsonNode ref(String name) {
        var schema = SCHEMAS.get(name);
        assertThat(schema).as("schema %s in the main OpenAPI", name).isNotNull();
        return schema;
    }

    private static JsonNode resolve(JsonNode schema) {
        while (schema.has("$ref")) {
            schema = ref(schema.get("$ref").asString().substring("#/components/schemas/".length()));
        }
        return schema;
    }

    private static void check(JsonNode value, JsonNode declared, String path) {
        final JsonNode schema = resolve(declared);
        if (value == null || value.isNull()) {
            return;
        }
        if (schema.has("oneOf") || schema.has("anyOf")) {
            for (JsonNode option : schema.has("oneOf") ? schema.get("oneOf") : schema.get("anyOf")) {
                var resolved = resolve(option);
                if (!"null".equals(resolved.path("type").asString(""))) {
                    check(value, resolved, path);
                    return;
                }
            }
            return;
        }
        if (schema.has("allOf")) {
            for (JsonNode part : schema.get("allOf")) {
                check(value, part, path);
            }
            return;
        }
        if (schema.has("properties")) {
            assertThat(value.isObject()).as("%s is an object", path).isTrue();
            Set<String> expected = new HashSet<>(schema.get("properties").propertyNames());
            Set<String> actual = new HashSet<>(value.propertyNames());
            assertThat(expected).as("%s: fields the main backend does not have", path).containsAll(actual);
            Set<String> required = new HashSet<>();
            schema.path("required").forEach(r -> required.add(r.asString()));
            assertThat(actual).as("%s: required fields", path).containsAll(required);
            for (String field : actual) {
                check(value.get(field), schema.get("properties").get(field), path + "." + field);
            }
            return;
        }
        if (schema.has("items")) {
            assertThat(value.isArray()).as("%s is an array", path).isTrue();
            value.forEach(item -> check(item, itemsOf(schema), path + "[]"));
        }
    }

    private static JsonNode itemsOf(JsonNode schema) {
        return schema.get("items");
    }
}
