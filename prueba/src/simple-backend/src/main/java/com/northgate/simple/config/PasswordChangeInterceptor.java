package com.northgate.simple.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.northgate.simple.identity.common.service.TokenService;
import com.northgate.simple.shared.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** A user who must change the password may only read itself, change it and handle the session. */
@Configuration
public class PasswordChangeInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/me", "/api/auth/csrf", "/api/auth/change-password",
                        "/api/auth/refresh", "/api/auth/logout", "/api/auth/login", "/api/auth/temporary-password");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && Boolean.TRUE.equals(token.getToken().getClaimAsBoolean(TokenService.MUST_CHANGE_PASSWORD))) {
            throw new ApiException(403, "PASSWORD_CHANGE_REQUIRED", "The password must be changed before continuing",
                    null);
        }
        return true;
    }
}
