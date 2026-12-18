package com.northgate.insurance.platform.internal.application.models.idempotency;

import java.util.Map;

/**
 * Successful response as persisted for replay: status, approved business
 * headers, content type and the exact serialized body.
 */
public record StoredResponse(
        int status,
        Map<String, String> headers,
        String contentType,
        String body) {

    public StoredResponse {

        if (status < 200 || status > 299) {
            throw new IllegalArgumentException(
                    "Only successful responses are stored");
        }

        headers = headers == null ? Map.of() : Map.copyOf(headers);

        if ((body == null) != (contentType == null)) {
            throw new IllegalArgumentException(
                    "Content type and body must be provided together");
        }
    }

    @Override
    public String toString() {
        return "StoredResponse[status=" + status + "]";
    }
}
