package com.northgate.insurance.platform.api.models.idempotency;

import java.net.URI;
import java.util.Map;
import java.util.Objects;

/**
 * Successful response produced by a business command. The executor serializes
 * the body, stores it with the status and the approved headers in the same
 * transaction, and returns exactly that serialization, so the first response
 * and every replay are byte-identical.
 *
 * @param status  successful (2xx) HTTP status
 * @param body    response DTO, or {@code null} for no body
 * @param headers business response headers; only approved headers
 *                ({@code Location}, {@code Content-Location}) are accepted
 */
public record IdempotencyResponse(
        int status,
        Object body,
        Map<String, String> headers) {

    public static final String LOCATION = "Location";

    public static final String CONTENT_LOCATION = "Content-Location";

    public IdempotencyResponse {

        if (status < 200 || status > 299) {
            throw new IllegalArgumentException(
                    "Only successful responses can be stored for idempotency");
        }

        headers = headers == null ? Map.of() : Map.copyOf(headers);

        for (var name : headers.keySet()) {

            if (!LOCATION.equals(name) && !CONTENT_LOCATION.equals(name)) {
                throw new IllegalArgumentException(
                        "Response header is not approved for idempotent replay: " + name);
            }
        }
    }

    public static IdempotencyResponse ok(Object body) {

        return new IdempotencyResponse(200, body, Map.of());
    }

    public static IdempotencyResponse created(URI location, Object body) {

        Objects.requireNonNull(location, "Location is required");

        return new IdempotencyResponse(
                201,
                body,
                Map.of(LOCATION, location.toString()));
    }
}
