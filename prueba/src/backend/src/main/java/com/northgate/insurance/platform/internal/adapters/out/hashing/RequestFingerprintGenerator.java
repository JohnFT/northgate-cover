package com.northgate.insurance.platform.internal.adapters.out.hashing;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;

import com.northgate.insurance.platform.api.models.idempotency.IdempotencyOperation;
import com.northgate.insurance.platform.internal.application.models.idempotency.RequestFingerprint;
import com.northgate.insurance.platform.internal.application.ports.RequestFingerprintGeneratorInterface;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * SHA-256 request fingerprint over a canonical JSON representation (format
 * version {@value #FORMAT_VERSION}, ADR 0002).
 *
 * <p>
 * Canonical input:
 *
 * <pre>
 * {"format":1,"operation":"&lt;code&gt;","payload":{…},"resources":{…}}
 * </pre>
 *
 * <ul>
 * <li>Values are converted to a JSON tree by a dedicated mapper with Jackson
 * defaults, independent of application-level mapper customizations: records
 * by component, enums by name, {@code java.time} values as ISO-8601
 * strings.</li>
 * <li>Object members are sorted by name (UTF-16 code unit order) at every
 * level; property order in the request never matters.</li>
 * <li>Members whose value is {@code null} are omitted, so an absent optional
 * field and an explicit {@code null} are equivalent. Array elements keep their
 * order, and {@code null} elements are kept.</li>
 * <li>Numbers are written as plain decimals with trailing zeros removed:
 * {@code 1000}, {@code 1000.0} and {@code 1.0E3} are equal; {@code 1000.01}
 * differs. Non-finite numbers are rejected.</li>
 * <li>Strings are written exactly as received, JSON-escaped; no trimming, case
 * folding or Unicode normalization.</li>
 * </ul>
 *
 * Only the digest is stored, never the canonical input.
 */
public class RequestFingerprintGenerator implements RequestFingerprintGeneratorInterface {

    public static final int FORMAT_VERSION = 1;

    private static final HexFormat HEX = HexFormat.of();

    private final JsonMapper canonicalMapper = JsonMapper.builder().build();

    @Override
    public RequestFingerprint generate(
            IdempotencyOperation operation,
            Map<String, Object> resourceIdentifiers,
            Object payload) {

        Objects.requireNonNull(operation, "Operation is required");

        var envelope = JsonNodeFactory.instance.objectNode();

        envelope.put("format", FORMAT_VERSION);
        envelope.put("operation", operation.code());
        envelope.set("resources", canonicalMapper.valueToTree(
                resourceIdentifiers == null ? Map.of() : resourceIdentifiers));
        envelope.set("payload", payload == null
                ? JsonNodeFactory.instance.nullNode()
                : canonicalMapper.valueToTree(payload));

        var canonical = new StringBuilder(256);

        write(envelope, canonical);

        return new RequestFingerprint(
                sha256(canonical.toString()),
                FORMAT_VERSION);
    }

    /** Visible for verification of the canonical form. */
    String canonicalize(JsonNode node) {

        var builder = new StringBuilder();

        write(node, builder);

        return builder.toString();
    }

    private void write(JsonNode node, StringBuilder out) {

        if (node == null || node.isNull() || node.isMissingNode()) {

            out.append("null");

        } else if (node.isObject()) {

            writeObject((ObjectNode) node, out);

        } else if (node.isArray()) {

            out.append('[');

            boolean first = true;

            for (var element : node.values()) {

                if (!first) {
                    out.append(',');
                }

                write(element, out);

                first = false;
            }

            out.append(']');

        } else if (node.isString()) {

            out.append(canonicalMapper.writeValueAsString(node.stringValue()));

        } else if (node.isNumber()) {

            out.append(canonicalNumber(node));

        } else if (node.isBoolean()) {

            out.append(node.booleanValue());

        } else {

            throw new IllegalArgumentException(
                    "Unsupported value in idempotent request: " + node.getNodeType());
        }
    }

    private void writeObject(ObjectNode node, StringBuilder out) {

        var names = new ArrayList<String>();

        for (var entry : node.properties()) {

            var value = entry.getValue();

            if (value != null && !value.isNull() && !value.isMissingNode()) {
                names.add(entry.getKey());
            }
        }

        names.sort(null);

        out.append('{');

        boolean first = true;

        for (var name : names) {

            if (!first) {
                out.append(',');
            }

            out.append(canonicalMapper.writeValueAsString(name));
            out.append(':');

            write(node.get(name), out);

            first = false;
        }

        out.append('}');
    }

    private static String canonicalNumber(JsonNode node) {

        if (node.isFloatingPointNumber() && !node.isBigDecimal()) {

            double value = node.doubleValue();

            if (Double.isNaN(value) || Double.isInfinite(value)) {
                throw new IllegalArgumentException(
                        "Non-finite numbers are not supported in idempotent requests");
            }
        }

        BigDecimal value = node.decimalValue();

        if (value.signum() == 0) {
            return "0";
        }

        return value.stripTrailingZeros().toPlainString();
    }

    private static String sha256(String canonical) {

        try {

            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));

            return HEX.formatHex(digest);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
