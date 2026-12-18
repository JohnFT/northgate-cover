package com.northgate.simple.defaults.marshallers;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.northgate.simple.defaults.beans.response.ErrorResponse;

/** Failure data → the single ErrorResponse bean. */
public final class ErrorMarshaller {

    private ErrorMarshaller() {
    }

    public static ErrorResponse toResponse(int status, String code, String message, Map<String, Object> details,
            List<ErrorResponse.FieldError> errors, Instant at) {
        return new ErrorResponse(status, code, message, details == null ? Map.of() : details,
                errors == null ? List.of() : errors, at);
    }

    public static ErrorResponse toResponse(int status, String code, String message, Instant at) {
        return toResponse(status, code, message, null, null, at);
    }
}
