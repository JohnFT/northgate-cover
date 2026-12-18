package com.northgate.simple.shared.exception;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

/** Turns every failure into the single ErrorResponse shape. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final Clock clock;

    public ApiExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> api(ApiException e, HttpServletRequest request) {
        return respond(e.status(), e.code(), e.getMessage(), e.details(), null, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e, HttpServletRequest request) {
        var result = e.getBindingResult();
        var fields = Stream.concat(
                result.getFieldErrors().stream().map(f -> new ErrorResponse.FieldError(f.getField(),
                        f.getDefaultMessage() == null ? "Invalid field value" : f.getDefaultMessage())),
                result.getGlobalErrors().stream().map(g -> new ErrorResponse.FieldError("_global",
                        g.getDefaultMessage() == null ? "Invalid request" : g.getDefaultMessage())))
                .toList();
        return respond(400, "VALIDATION_ERROR", "One or more request fields are invalid.", null, fields, request);
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class })
    ResponseEntity<ErrorResponse> unreadable(Exception e, HttpServletRequest request) {
        return respond(400, "MALFORMED_REQUEST", "The request could not be read", null, null, request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ErrorResponse> missingHeader(MissingRequestHeaderException e, HttpServletRequest request) {
        return respond(400, "MISSING_HEADER", "Header " + e.getHeaderName() + " is required", null, null, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> denied(AccessDeniedException e, HttpServletRequest request) {
        return respond(403, "FORBIDDEN", "You are not allowed to do this", null, null, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> notFound(NoResourceFoundException e, HttpServletRequest request) {
        return respond(404, "NOT_FOUND", "Resource not found", null, null, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> method(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        return respond(405, "METHOD_NOT_ALLOWED", "Method not allowed", null, null, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e, HttpServletRequest request) {
        LOG.error("Unexpected error", e);
        return respond(500, "INTERNAL_ERROR", "Unexpected error", null, null, request);
    }

    private ResponseEntity<ErrorResponse> respond(int status, String code, String detail,
            Map<String, Object> metadata, List<ErrorResponse.FieldError> fields, HttpServletRequest request) {
        var body = ErrorMarshaller.toResponse(status, code, detail, metadata, fields, request, clock.instant());
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }
}
