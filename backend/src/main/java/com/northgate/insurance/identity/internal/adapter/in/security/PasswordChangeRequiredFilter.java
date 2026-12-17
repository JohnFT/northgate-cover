package com.northgate.insurance.identity.internal.adapter.in.security;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.northgate.insurance.identity.internal.adapter.in.security.authentication.NorthgateAuthenticationToken;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Keeps a user who signed in with a temporary password away from everything
 * but changing it: any other request answers 403
 * {@code PASSWORD_CHANGE_REQUIRED}. Changing the password revokes the session,
 * so the next login is unrestricted.
 *
 * <p>
 * Runs in the security filter chain right after bearer token authentication.
 * It is deliberately not a bean, so the servlet container does not register it
 * a second time outside the chain.
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private static final List<RequestMatcher> ALLOWED = List.of(
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/auth/me"),
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/auth/csrf"),
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/change-password"),
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/refresh"),
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/logout"));

    private final HandlerExceptionResolver exceptionResolver;

    public PasswordChangeRequiredFilter(HandlerExceptionResolver exceptionResolver) {

        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {

        var authentication = SecurityContextHolder.getContext().getAuthentication();

        boolean restricted = authentication instanceof NorthgateAuthenticationToken token
                && token.isPasswordChangeRequired()
                && ALLOWED.stream().noneMatch(matcher -> matcher.matches(request));

        if (!restricted) {
            chain.doFilter(request, response);
            return;
        }

        var exception = new BusinessException(
                ErrorCode.PASSWORD_CHANGE_REQUIRED,
                "The password must be changed before continuing");

        var resolved = exceptionResolver.resolveException(request, response, null, exception);

        if (resolved == null && !response.isCommitted()) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        }
    }
}
