package com.northgate.insurance.platform.internal.configuration;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Contract version 1: {@code /api/v1/x} is served as {@code /api/x}, the same
 * contract the simple backend exposes, so the BFF can call either backend with
 * one path. Unversioned paths keep working. Runs before security.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiVersionAliasFilter extends OncePerRequestFilter {

    static final String VERSION_PREFIX = "/api/v1/";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        if (!uri.startsWith(VERSION_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        String path = "/api/" + uri.substring(VERSION_PREFIX.length());
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getRequestURI() {
                return getContextPath() + path;
            }

            @Override
            public String getServletPath() {
                return path;
            }

            @Override
            public StringBuffer getRequestURL() {
                var url = new StringBuffer(getScheme()).append("://").append(getServerName());
                if (getServerPort() > 0) {
                    url.append(':').append(getServerPort());
                }
                return url.append(getRequestURI());
            }
        }, response);
    }
}
