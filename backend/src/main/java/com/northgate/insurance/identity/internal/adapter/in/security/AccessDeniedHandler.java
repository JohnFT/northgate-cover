package com.northgate.insurance.identity.internal.adapter.in.security;

import java.io.IOException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class AccessDeniedHandler implements
        org.springframework.security.web.access.AccessDeniedHandler {

    private final HandlerExceptionResolver exceptionResolver;

    public AccessDeniedHandler(
            HandlerExceptionResolver exceptionResolver) {

        this.exceptionResolver = exceptionResolver;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException)
            throws IOException, ServletException {

        if (response.isCommitted()) {
            return;
        }

        var exception = new BusinessException(
                ErrorCode.ACCESS_DENIED,
                "You do not have permission to access this resource");

        var resolved = exceptionResolver.resolveException(
                request,
                response,
                null,
                exception);

        if (resolved == null && !response.isCommitted()) {

            response.setStatus(
                    HttpServletResponse.SC_FORBIDDEN);
        }
    }
}