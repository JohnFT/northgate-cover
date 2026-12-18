package com.northgate.simple.shared.web;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

/** The X-Correlation-ID of a request, or a new one; stored on the request so every log and error shares it. */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-ID";
    private static final String ATTRIBUTE = CorrelationId.class.getName();

    private CorrelationId() {
    }

    public static String of(HttpServletRequest request) {
        if (request.getAttribute(ATTRIBUTE) instanceof String id) {
            return id;
        }
        String header = request.getHeader(HEADER);
        String id = header == null || header.isBlank() || header.length() > 100 ? UUID.randomUUID().toString()
                : header.strip();
        request.setAttribute(ATTRIBUTE, id);
        return id;
    }
}
