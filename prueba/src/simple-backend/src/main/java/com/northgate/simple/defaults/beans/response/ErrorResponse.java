package com.northgate.simple.defaults.beans.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Single error shape for every failure. */
public record ErrorResponse(int status, String code, String message, Map<String, Object> details,
        List<FieldError> errors, Instant timestamp) {

    public record FieldError(String field, String message) {
    }
}
