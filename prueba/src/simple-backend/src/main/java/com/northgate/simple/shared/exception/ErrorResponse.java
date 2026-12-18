package com.northgate.simple.shared.exception;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Single error shape for every failure, the same problem+json body the main
 * backend returns: {@code code} is the stable key clients branch on.
 */
public record ErrorResponse(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        String code,
        String correlationId,
        Instant timestamp,
        Map<String, Object> metadata,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldError> errors) {

    public record FieldError(String field, String message) {
    }
}
