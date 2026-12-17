package com.northgate.insurance.platform.internal.adapters.in.web.exceptions;

import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.northgate.insurance.platform.internal.adapters.in.web.filters.CorrelationIdFilter;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler
        extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(
            GlobalExceptionHandler.class);

    private static final String CORRELATION_ID_HEADER = CorrelationIdFilter.HEADER_NAME;

    private static final String CORRELATION_ID_KEY = CorrelationIdFilter.ATTRIBUTE_NAME;

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    // 1. Business exceptions

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> handleBusinessException(
            BusinessException exception,
            HttpServletRequest request) {

        var status = HttpErrorMapper.toHttpStatus(
                exception.getCode());

        var correlationId = resolveCorrelationId(request);

        if (status.is5xxServerError()) {

            LOGGER.error(
                    "Internal business failure. code={}, correlationId={}",
                    exception.getCode(),
                    correlationId,
                    exception);

            return buildResponse(
                    status,
                    status == HttpStatus.SERVICE_UNAVAILABLE
                            ? ErrorCode.SERVICE_UNAVAILABLE
                            : ErrorCode.INTERNAL_SERVER_ERROR,
                    status == HttpStatus.SERVICE_UNAVAILABLE
                            ? "The service is temporarily unavailable."
                            : "An unexpected error occurred.",
                    Map.of(),
                    request);
        }

        if (status == HttpStatus.UNAUTHORIZED) {

            // Session and refresh token failures are reported as
            // AUTHENTICATION_FAILED so that responses do not disclose whether a
            // session exists, expired or was revoked. The specific code is
            // logged for diagnostics only. AUTHENTICATION_FAILED messages are
            // generic by contract and are kept as they are.

            LOGGER.warn(
                    "Authentication rejected. code={}, correlationId={}",
                    exception.getCode(),
                    correlationId);

            return buildResponse(
                    status,
                    ErrorCode.AUTHENTICATION_FAILED,
                    exception.getCode() == ErrorCode.AUTHENTICATION_FAILED
                            ? exception.getMessage()
                            : "Authentication failed.",
                    Map.of(),
                    request);
        }

        LOGGER.warn(
                "Business operation rejected. code={}, correlationId={}",
                exception.getCode(),
                correlationId);

        return buildResponse(
                status,
                exception.getCode(),
                exception.getMessage(),
                getPublicMetadata(exception),
                request);
    }

    // 2. Concurrent modifications

    @ExceptionHandler({
            ConcurrentModificationException.class,
            ConcurrencyFailureException.class,
            OptimisticLockException.class,
            PessimisticLockException.class
    })
    public ResponseEntity<Object> handleConcurrentModification(
            Exception exception,
            HttpServletRequest request) {

        LOGGER.warn(
                "Concurrent modification detected. correlationId={}",
                resolveCorrelationId(request));

        return buildResponse(
                HttpStatus.CONFLICT,
                ErrorCode.CONCURRENT_MODIFICATION,
                "The resource was modified by another operation. "
                        + "Refresh the resource before trying again.",
                Map.of(),
                request);
    }

    // 3. Database integrity violations

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            HttpServletRequest request) {

        LOGGER.error(
                "Database integrity violation. correlationId={}",
                resolveCorrelationId(request),
                exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.",
                Map.of(),
                request);
    }

    // 4. Unexpected exceptions

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(
            Exception exception,
            HttpServletRequest request) {

        LOGGER.error(
                "Unexpected request failure. correlationId={}",
                resolveCorrelationId(request),
                exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.",
                Map.of(),
                request);
    }

    // 5. Spring MVC exceptions

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest webRequest) {

        if (!(webRequest instanceof ServletWebRequest servletRequest)) {

            return super.handleExceptionInternal(
                    exception,
                    body,
                    headers,
                    statusCode,
                    webRequest);
        }

        var request = servletRequest.getRequest();

        var correlationId = resolveCorrelationId(request);

        if (statusCode.is5xxServerError()) {

            LOGGER.error(
                    "Spring MVC failure. correlationId={}",
                    correlationId,
                    exception);
        }

        var code = resolveFrameworkErrorCode(statusCode);

        var detail = resolveFrameworkDetail(statusCode);

        var problem = createProblem(
                statusCode,
                code,
                detail,
                Map.of(),
                request);

        var responseHeaders = new HttpHeaders();

        responseHeaders.putAll(headers);

        responseHeaders.setContentType(
                MediaType.APPLICATION_PROBLEM_JSON);

        responseHeaders.set(
                CORRELATION_ID_HEADER,
                correlationId);

        return super.handleExceptionInternal(
                exception,
                problem,
                responseHeaders,
                statusCode,
                webRequest);
    }

    // 6. Build HTTP response

    private ResponseEntity<Object> buildResponse(
            HttpStatusCode status,
            ErrorCode code,
            String detail,
            Map<String, Object> metadata,
            HttpServletRequest request) {

        var problem = createProblem(
                status,
                code,
                detail,
                metadata,
                request);

        return ResponseEntity
                .status(status)
                .contentType(
                        MediaType.APPLICATION_PROBLEM_JSON)
                .header(
                        CORRELATION_ID_HEADER,
                        resolveCorrelationId(request))
                .body(problem);
    }

    // 7. Create RFC 9457 ProblemDetail

    private ProblemDetail createProblem(
            HttpStatusCode status,
            ErrorCode code,
            String detail,
            Map<String, Object> metadata,
            HttpServletRequest request) {

        var problem = ProblemDetail.forStatusAndDetail(
                status,
                detail);

        var httpStatus = HttpStatus.resolve(
                status.value());

        if (httpStatus != null) {

            problem.setTitle(
                    httpStatus.getReasonPhrase());
        }

        problem.setType(
                URI.create(
                        "urn:northgate:error:"
                                + code.name()
                                        .toLowerCase(Locale.ROOT)
                                        .replace('_', '-')));

        problem.setInstance(
                URI.create(request.getRequestURI()));

        problem.setProperty(
                "code",
                code.name());

        problem.setProperty(
                CORRELATION_ID_KEY,
                resolveCorrelationId(request));

        problem.setProperty(
                "timestamp",
                clock.instant().toString());

        if (!metadata.isEmpty()) {

            problem.setProperty(
                    "metadata",
                    metadata);
        }

        return problem;
    }

    // 8. Public metadata allowlist

    private Map<String, Object> getPublicMetadata(
            BusinessException exception) {

        if (exception.getCode() != ErrorCode.INVALID_INSURED_VALUE) {

            return Map.of();
        }

        var metadata = exception.getMetadata();

        var minimum = metadata.get("minimum");
        var maximum = metadata.get("maximum");
        var currency = metadata.get("currency");

        if (minimum instanceof java.math.BigDecimal
                && maximum instanceof java.math.BigDecimal
                && currency instanceof String currencyCode
                && currencyCode.matches("[A-Z]{3}")) {

            return Map.of(
                    "minimum", minimum,
                    "maximum", maximum,
                    "currency", currency);
        }

        return Map.of();
    }

    // 9. Framework error codes

    private ErrorCode resolveFrameworkErrorCode(
            HttpStatusCode status) {

        return switch (status.value()) {

            case 400 -> ErrorCode.INVALID_REQUEST;

            case 401 -> ErrorCode.AUTHENTICATION_FAILED;

            case 403 -> ErrorCode.ACCESS_DENIED;

            case 404 -> ErrorCode.RESOURCE_NOT_FOUND;

            case 409 -> ErrorCode.CONCURRENT_MODIFICATION;

            case 503 -> ErrorCode.SERVICE_UNAVAILABLE;

            default -> status.is5xxServerError()
                    ? ErrorCode.INTERNAL_SERVER_ERROR
                    : ErrorCode.INVALID_REQUEST;
        };
    }

    private String resolveFrameworkDetail(
            HttpStatusCode status) {

        return switch (status.value()) {

            case 400 -> "The request contains invalid data.";

            case 401 -> "Authentication is required.";

            case 403 -> "Access to this resource is denied.";

            case 404 -> "The requested resource was not found.";

            case 405 -> "The HTTP method is not supported.";

            case 406 -> "The requested response format is not supported.";

            case 415 -> "The request content type is not supported.";

            case 503 -> "The service is temporarily unavailable.";

            default -> status.is5xxServerError()
                    ? "An unexpected error occurred."
                    : "The request could not be processed.";
        };
    }

    // 10. Correlation ID resolution

    private String resolveCorrelationId(
            HttpServletRequest request) {

        var existing = request.getAttribute(
                CORRELATION_ID_KEY);

        if (existing instanceof String correlationId
                && !correlationId.isBlank()) {

            return correlationId;
        }

        var correlationId = MDC.get(
                CORRELATION_ID_KEY);

        if (correlationId == null
                || correlationId.isBlank()) {

            correlationId = UUID.randomUUID().toString();
        }

        request.setAttribute(
                CORRELATION_ID_KEY,
                correlationId);

        return correlationId;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest webRequest) {

        if (!(webRequest instanceof ServletWebRequest servletRequest)) {

            return super.handleMethodArgumentNotValid(
                    exception,
                    headers,
                    status,
                    webRequest);
        }

        var request = servletRequest.getRequest();

        List<FieldValidationError> errors = new ArrayList<>();

        // 1. Field-level validation errors

        for (var fieldError : exception.getBindingResult().getFieldErrors()) {

            errors.add(
                    new FieldValidationError(
                            fieldError.getField(),
                            fieldError.getCode() != null
                                    ? fieldError.getCode()
                                    : "Invalid",
                            fieldError.getDefaultMessage() != null
                                    ? fieldError.getDefaultMessage()
                                    : "Invalid field value"));
        }

        // 2. Object-level validation errors

        for (var globalError : exception.getBindingResult().getGlobalErrors()) {

            errors.add(
                    new FieldValidationError(
                            "_global",
                            globalError.getCode() != null
                                    ? globalError.getCode()
                                    : "Invalid",
                            globalError.getDefaultMessage() != null
                                    ? globalError.getDefaultMessage()
                                    : "Invalid request"));
        }

        // 3. Create standardized ProblemDetail

        var problem = createProblem(
                status,
                ErrorCode.VALIDATION_ERROR,
                "One or more request fields are invalid.",
                Map.of(),
                request);

        problem.setProperty(
                "errors",
                List.copyOf(errors));

        // 4. Log validation failure

        LOGGER.warn(
                "Request validation failed. errorCount={}, correlationId={}",
                errors.size(),
                resolveCorrelationId(request));

        // 5. Preserve framework headers

        var responseHeaders = new HttpHeaders();

        responseHeaders.putAll(headers);

        responseHeaders.setContentType(
                MediaType.APPLICATION_PROBLEM_JSON);

        responseHeaders.set(
                CORRELATION_ID_HEADER,
                resolveCorrelationId(request));

        // 6. Return response

        return super.handleExceptionInternal(
                exception,
                problem,
                responseHeaders,
                status,
                webRequest);
    }
}