package com.northgate.simple.shared.exception;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;

import com.northgate.simple.shared.web.CorrelationId;

import jakarta.servlet.http.HttpServletRequest;

/** Failure data → the single ErrorResponse bean. */
public final class ErrorMarshaller {

    private ErrorMarshaller() {
    }

    public static ErrorResponse toResponse(int status, String code, String detail, Map<String, Object> metadata,
            List<ErrorResponse.FieldError> errors, HttpServletRequest request, Instant at) {
        var resolved = HttpStatus.resolve(status);
        return new ErrorResponse(
                "urn:northgate:error:" + code.toLowerCase(Locale.ROOT).replace('_', '-'),
                resolved == null ? "Error" : resolved.getReasonPhrase(),
                status,
                detail,
                request.getRequestURI(),
                code,
                CorrelationId.of(request),
                at,
                metadata == null ? Map.of() : metadata,
                errors == null ? List.of() : errors);
    }

    public static ErrorResponse toResponse(int status, String code, String detail, HttpServletRequest request,
            Instant at) {
        return toResponse(status, code, detail, null, null, request, at);
    }
}
