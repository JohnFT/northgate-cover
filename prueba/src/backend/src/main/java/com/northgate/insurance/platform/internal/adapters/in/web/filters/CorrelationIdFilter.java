package com.northgate.insurance.platform.internal.adapters.in.web.filters;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Correlation-ID";

    public static final String ATTRIBUTE_NAME = "correlationId";

    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // 1. Resolve correlation ID

        var correlationId = resolveCorrelationId(request);

        // 2. Store correlation ID in request

        request.setAttribute(
                ATTRIBUTE_NAME,
                correlationId);

        // 3. Include correlation ID in response

        response.setHeader(
                HEADER_NAME,
                correlationId);

        // 4. Preserve previous logging context

        var previousCorrelationId = MDC.get(MDC_KEY);

        MDC.put(
                MDC_KEY,
                correlationId);

        try {

            // 5. Continue request processing

            filterChain.doFilter(
                    request,
                    response);

        } finally {

            // 6. Restore logging context

            if (previousCorrelationId == null) {

                MDC.remove(MDC_KEY);

            } else {

                MDC.put(
                        MDC_KEY,
                        previousCorrelationId);
            }
        }
    }

    private String resolveCorrelationId(
            HttpServletRequest request) {

        var existing = request.getAttribute(
                ATTRIBUTE_NAME);

        if (existing instanceof String value
                && isValidUuid(value)) {

            return UUID.fromString(value).toString();
        }

        var header = request.getHeader(
                HEADER_NAME);

        if (isValidUuid(header)) {

            return UUID.fromString(header).toString();
        }

        return UUID.randomUUID().toString();
    }

    private boolean isValidUuid(String value) {

        if (value == null || value.length() != 36) {

            return false;
        }

        try {

            var uuid = UUID.fromString(value);

            return uuid.toString()
                    .equalsIgnoreCase(value);

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }
}