package com.northgate.insurance.platform.api.models.idempotency;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/**
 * Committed outcome of an idempotent command: either the response of the
 * execution that has just committed, or the stored response of an earlier
 * execution ({@link #replayed()}).
 *
 * <p>
 * Only the stored status, approved business headers, content type and body
 * are carried. Correlation id, {@code Date}, cookies and transport headers
 * always belong to the current HTTP exchange.
 */
public record IdempotencyResult(
        int status,
        Map<String, String> headers,
        String contentType,
        byte[] body,
        boolean replayed) {

    /** Response header set to {@code true} on replayed responses only. */
    public static final String REPLAYED_HEADER = "Idempotency-Replayed";

    public IdempotencyResult {

        headers = headers == null ? Map.of() : Map.copyOf(headers);

        if ((body == null) != (contentType == null)) {
            throw new IllegalArgumentException(
                    "Content type and body must be provided together");
        }

        body = body == null ? null : body.clone();
    }

    @Override
    public byte[] body() {
        return body == null ? null : body.clone();
    }

    public ResponseEntity<byte[]> toResponseEntity() {

        var responseHeaders = new HttpHeaders();

        headers.forEach(responseHeaders::set);

        if (contentType != null) {
            responseHeaders.set(HttpHeaders.CONTENT_TYPE, contentType);
        }

        if (replayed) {
            responseHeaders.set(REPLAYED_HEADER, "true");
        }

        return ResponseEntity
                .status(status)
                .headers(responseHeaders)
                .body(body());
    }

    @Override
    public boolean equals(Object other) {

        return other instanceof IdempotencyResult that
                && status == that.status
                && replayed == that.replayed
                && headers.equals(that.headers)
                && Objects.equals(contentType, that.contentType)
                && Arrays.equals(body, that.body);
    }

    @Override
    public int hashCode() {

        return Objects.hash(status, headers, contentType, replayed)
                * 31 + Arrays.hashCode(body);
    }

    @Override
    public String toString() {

        return "IdempotencyResult[status=" + status
                + ", replayed=" + replayed + "]";
    }
}
