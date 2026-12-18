package com.northgate.simple.defaults.controllers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.northgate.simple.defaults.beans.response.ErrorResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.marshallers.ErrorMarshaller;
import java.time.Clock;

/** Turns every failure into the single ErrorResponse shape. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final Clock clock;

    public ApiExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> api(ApiException e) {
        return respond(error(e.status(), e.code(), e.getMessage(), e.details(), null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e) {
        var fields = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        return respond(error(400, "VALIDATION_ERROR", "The request has invalid fields", null, fields));
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
    ResponseEntity<ErrorResponse> unreadable(Exception e) {
        return respond(error(400, "MALFORMED_REQUEST", "The request could not be read", null, null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> denied(AccessDeniedException e) {
        return respond(error(403, "FORBIDDEN", "You are not allowed to do this", null, null));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> notFound(NoResourceFoundException e) {
        return respond(error(404, "NOT_FOUND", "Resource not found", null, null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e) {
        LOG.error("Unexpected error", e);
        return respond(error(500, "INTERNAL_ERROR", "Unexpected error", null, null));
    }

    private ErrorResponse error(int status, String code, String message, java.util.Map<String, Object> details,
            java.util.List<ErrorResponse.FieldError> fields) {
        return ErrorMarshaller.toResponse(status, code, message, details, fields, clock.instant());
    }

    private static ResponseEntity<ErrorResponse> respond(ErrorResponse body) {
        return ResponseEntity.status(body.status()).body(body);
    }
}
