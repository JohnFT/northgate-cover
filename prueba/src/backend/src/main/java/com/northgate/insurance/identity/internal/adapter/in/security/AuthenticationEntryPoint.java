package com.northgate.insurance.identity.internal.adapter.in.security;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class AuthenticationEntryPoint implements
        org.springframework.security.web.AuthenticationEntryPoint {

    private final HandlerExceptionResolver exceptionResolver;

    public AuthenticationEntryPoint(
            HandlerExceptionResolver exceptionResolver) {

        this.exceptionResolver = exceptionResolver;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException)
            throws IOException, ServletException {

        if (response.isCommitted()) {
            return;
        }

        // An internal failure while authenticating (for example, the database
        // is unavailable) is not an authentication failure: report it through
        // the global handler as a sanitized server error.
        if (authenticationException instanceof AuthenticationServiceException serviceException) {

            resolveInternalFailure(request, response, serviceException);

            return;
        }

        response.setHeader(
                HttpHeaders.WWW_AUTHENTICATE,
                "Bearer");

        var exception = new BusinessException(
                ErrorCode.AUTHENTICATION_FAILED,
                "Authentication is required");

        var resolved = exceptionResolver.resolveException(
                request,
                response,
                null,
                exception);

        if (resolved == null && !response.isCommitted()) {

            response.setStatus(
                    HttpServletResponse.SC_UNAUTHORIZED);
        }
    }

    private void resolveInternalFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationServiceException exception) {

        Exception failure = exception.getCause() instanceof Exception cause
                ? cause
                : exception;

        var resolved = exceptionResolver.resolveException(
                request,
                response,
                null,
                failure);

        if (resolved == null && !response.isCommitted()) {

            response.setStatus(
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
}
