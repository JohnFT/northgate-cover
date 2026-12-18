package com.northgate.insurance.projection.internal.adapter.in.messaging;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

import com.northgate.insurance.projection.internal.application.exceptions.MalformedEnvelopeException;
import com.northgate.insurance.projection.internal.application.models.ProjectedEventKind;
import com.northgate.insurance.shared.messaging.IntegrationEvent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Decodes the wire envelope written by the platform publisher
 * ({@code JsonIntegrationEventSerializer}, ADR 0004) into an
 * {@link IntegrationEvent}. Strict about the envelope (every field present
 * and well typed, supported schema version, count required from schema 2);
 * tolerant about unknown envelope fields. The payload must be a JSON object;
 * it is kept as JSON text for the payload reader. Decimals are read as
 * {@code BigDecimal}, never as {@code double}, so monetary scale is
 * preserved.
 */
public class IntegrationEventEnvelopeReader {

    /** Upper bound of an accepted message body. */
    public static final int MAX_BODY_BYTES = 256 * 1024;

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public IntegrationEvent read(byte[] body) {

        if (body == null || body.length == 0) {
            throw new MalformedEnvelopeException("Empty message body");
        }

        if (body.length > MAX_BODY_BYTES) {
            throw new MalformedEnvelopeException("Message body exceeds " + MAX_BODY_BYTES + " bytes");
        }

        JsonNode root;

        try {
            root = mapper.readTree(body);
        } catch (JacksonException exception) {
            throw new MalformedEnvelopeException("Message body is not valid JSON", exception);
        }

        if (root == null || !root.isObject()) {
            throw new MalformedEnvelopeException("Envelope must be a JSON object");
        }

        int schemaVersion = requiredInt(root, "schemaVersion");

        if (!ProjectedEventKind.SUPPORTED_SCHEMA_VERSIONS.contains(schemaVersion)) {
            throw new MalformedEnvelopeException("Unsupported schema version " + schemaVersion);
        }

        Integer versionEventCount = optionalInt(root, "versionEventCount");

        if (schemaVersion >= IntegrationEvent.COUNTED_SCHEMA_VERSION && versionEventCount == null) {
            throw new MalformedEnvelopeException("Schema " + schemaVersion + " requires versionEventCount");
        }

        JsonNode payload = root.get("payload");

        if (payload == null || !payload.isObject()) {
            throw new MalformedEnvelopeException("payload must be a JSON object");
        }

        try {
            return new IntegrationEvent(
                    requiredUuid(root, "eventId"),
                    requiredText(root, "eventType"),
                    schemaVersion,
                    requiredText(root, "aggregateType"),
                    requiredUuid(root, "aggregateId"),
                    requiredLong(root, "aggregateVersion"),
                    requiredInt(root, "eventSequence"),
                    versionEventCount,
                    requiredInstant(root, "occurredAt"),
                    requiredUuid(root, "correlationId"),
                    requiredUuid(root, "causationId"),
                    requiredText(root, "routingKey"),
                    mapper.writeValueAsString(payload));
        } catch (IllegalArgumentException | JacksonException exception) {
            throw new MalformedEnvelopeException("Invalid envelope: " + exception.getMessage(), exception);
        }
    }

    private static JsonNode required(JsonNode root, String field) {
        JsonNode node = root.get(field);

        if (node == null || node.isNull()) {
            throw new MalformedEnvelopeException("Missing envelope field " + field);
        }

        return node;
    }

    private static String requiredText(JsonNode root, String field) {
        JsonNode node = required(root, field);

        if (!node.isString() || node.asString().isBlank()) {
            throw new MalformedEnvelopeException("Envelope field " + field + " must be a non-blank string");
        }

        return node.asString();
    }

    private static UUID requiredUuid(JsonNode root, String field) {
        try {
            return UUID.fromString(requiredText(root, field));
        } catch (IllegalArgumentException exception) {
            throw new MalformedEnvelopeException("Envelope field " + field + " must be a UUID");
        }
    }

    private static Instant requiredInstant(JsonNode root, String field) {
        try {
            return Instant.parse(requiredText(root, field));
        } catch (DateTimeParseException exception) {
            throw new MalformedEnvelopeException("Envelope field " + field + " must be an ISO-8601 instant");
        }
    }

    private static long requiredLong(JsonNode root, String field) {
        JsonNode node = required(root, field);

        if (!node.isIntegralNumber() || !node.canConvertToLong()) {
            throw new MalformedEnvelopeException("Envelope field " + field + " must be an integer");
        }

        return node.asLong();
    }

    private static int requiredInt(JsonNode root, String field) {
        JsonNode node = required(root, field);

        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw new MalformedEnvelopeException("Envelope field " + field + " must be an integer");
        }

        return node.asInt();
    }

    private static Integer optionalInt(JsonNode root, String field) {
        JsonNode node = root.get(field);

        if (node == null || node.isNull()) {
            return null;
        }

        return requiredInt(root, field);
    }
}
