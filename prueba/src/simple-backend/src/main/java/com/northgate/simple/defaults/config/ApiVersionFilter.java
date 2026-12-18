package com.northgate.simple.defaults.config;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Versioned routes fall back to the defaults: {@code /api/v1/x} goes to a v1
 * controller when one maps it, otherwise it is served as {@code /api/x}. Runs
 * before security, so authorization rules see the path that is served.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiVersionFilter extends OncePerRequestFilter {

    static final String VERSION_PREFIX = "/api/v1/";

    private final HandlerMapping handlers;

    public ApiVersionFilter(@Qualifier("requestMappingHandlerMapping") HandlerMapping handlers) {
        this.handlers = handlers;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith(VERSION_PREFIX) && !hasVersionedHandler(request)) {
            chain.doFilter(new DefaultVersionRequest(request, "/api/" + uri.substring(VERSION_PREFIX.length())),
                    response);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean hasVersionedHandler(HttpServletRequest request) {
        try {
            ServletRequestPathUtils.parseAndCache(request);
            return handlers.getHandler(request) != null;
        } catch (Exception e) {
            // A matching route that rejects the request (method, media type…) still belongs to v1.
            return true;
        } finally {
            ServletRequestPathUtils.clearParsedRequestPath(request);
        }
    }

    /** The same request, seen at its default (unversioned) path. */
    private static final class DefaultVersionRequest extends HttpServletRequestWrapper {

        private final String path;

        DefaultVersionRequest(HttpServletRequest request, String path) {
            super(request);
            this.path = path;
        }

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
    }
}
