package com.northgate.insurance.platform.internal.adapters.in.web.exceptions;

import java.util.Objects;

import org.springframework.http.HttpStatus;

import com.northgate.insurance.shared.exceptions.ErrorCode;

public final class HttpErrorMapper {

    private HttpErrorMapper() {
    }

    public static HttpStatus toHttpStatus(ErrorCode code) {

        Objects.requireNonNull(
                code,
                "Error code is required");

        return switch (code) {

            // 400 — Bad Request

            case VALIDATION_ERROR,
                    INVALID_REQUEST,
                    INVALID_INSURED_VALUE,
                    INVALID_CURRENCY,
                    INVALID_BUSINESS_TYPE,
                    INVALID_QUOTE_VALIDITY,
                    INVALID_START_DATE,
                    INVALID_EFFECTIVE_DATE,
                    INVALID_PASSWORD,
                    INVALID_BUSINESS_ID,
                    UNSUPPORTED_CURRENCY,
                    INVALID_MARKET_CONFIGURATION,
                    INVALID_MARKET_ACTIVATION,
                    PASSWORD_POLICY_VIOLATION,
                    PASSWORD_REUSE_NOT_ALLOWED,
                    INSURED_VALUE_UNCHANGED ->
                HttpStatus.BAD_REQUEST;

            // 401 — Unauthorized

            case AUTHENTICATION_FAILED,
                    SESSION_NOT_FOUND,
                    SESSION_EXPIRED,
                    SESSION_REVOKED,
                    SESSION_NOT_ACTIVE,
                    INVALID_REFRESH_TOKEN,
                    REFRESH_TOKEN_REUSE_DETECTED ->
                HttpStatus.UNAUTHORIZED;

            // 403 — Forbidden

            case ACCESS_DENIED,
                    PASSWORD_CHANGE_REQUIRED,
                    USER_INACTIVE,
                    CREDENTIALS_LOCKED ->
                HttpStatus.FORBIDDEN;

            // 404 — Not Found

            case RESOURCE_NOT_FOUND,
                    USER_NOT_FOUND,
                    CREDENTIALS_NOT_FOUND,
                    QUOTE_NOT_FOUND,
                    POLICY_NOT_FOUND,
                    MARKET_VERSION_NOT_FOUND,
                    MARKET_ACTIVATION_NOT_FOUND ->
                HttpStatus.NOT_FOUND;

            // 409 — Conflict

            case CONCURRENT_MODIFICATION,
                    IDEMPOTENCY_CONFLICT,
                    USER_ALREADY_EXISTS,
                    USER_ALREADY_ACTIVE,
                    USER_ALREADY_INACTIVE,
                    CREDENTIALS_ALREADY_EXIST,
                    CREDENTIALS_NOT_LOCKED,
                    ROLE_ALREADY_ASSIGNED,
                    ROLE_NOT_ASSIGNED,
                    LAST_ADMINISTRATOR_PROTECTED,
                    QUOTE_EXPIRED,
                    QUOTE_ALREADY_ISSUED,
                    QUOTE_REVIEW_REQUIRED,
                    QUOTE_REJECTED,
                    QUOTE_REVIEW_NOT_PENDING,
                    POLICY_ALREADY_EXISTS,
                    POLICY_START_DATE_IN_PAST,
                    POLICY_NOT_ACTIVE,
                    ENDORSEMENT_ALREADY_SCHEDULED, ENDORSEMENT_NOT_PENDING,
                    CANCELLATION_ALREADY_SCHEDULED,
                    CANCELLATION_NOT_SCHEDULED,
                    CANCELLATION_ALREADY_EFFECTIVE,
                    OUTBOX_MESSAGE_NOT_FAILED,
                    OUTBOX_MESSAGE_NOT_REPLAYABLE,
                    MARKET_ACTIVATION_OVERLAP,
                    MARKET_ACTIVATION_NOT_CHANGEABLE ->
                HttpStatus.CONFLICT;

            // 500 — Internal Server Error

            case INTERNAL_SERVER_ERROR,
                    MARKET_CONFIGURATION_NOT_FOUND,
                    PREMIUM_MOVEMENT_NOT_FOUND,
                    PREMIUM_MOVEMENT_ALREADY_EXISTS,
                    INVALID_PREMIUM_MOVEMENT,
                    INVALID_MOVEMENT_REFERENCE,
                    PREMIUM_RECONCILIATION_FAILED,
                    REFRESH_TOKEN_GENERATION_FAILED,
                    ACCESS_TOKEN_GENERATION_FAILED ->
                HttpStatus.INTERNAL_SERVER_ERROR;

            // 503 — Service Unavailable

            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }
}