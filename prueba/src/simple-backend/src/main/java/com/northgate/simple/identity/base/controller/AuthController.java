package com.northgate.simple.identity.base.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.identity.base.dto.request.ChangePasswordRequest;
import com.northgate.simple.identity.base.dto.request.IssueTemporaryPasswordRequest;
import com.northgate.simple.identity.base.dto.request.LoginRequest;
import com.northgate.simple.identity.base.dto.response.CurrentUserResponse;
import com.northgate.simple.identity.base.dto.response.LoginResponse;
import com.northgate.simple.identity.base.dto.response.RefreshTokenResponse;
import com.northgate.simple.identity.base.dto.response.TemporaryPasswordRecipientResponse;
import com.northgate.simple.identity.base.interfaces.ChangePasswordTaskInterface;
import com.northgate.simple.identity.base.interfaces.GetCurrentUserTaskInterface;
import com.northgate.simple.identity.base.interfaces.IssueTemporaryPasswordTaskInterface;
import com.northgate.simple.identity.base.interfaces.LoginTaskInterface;
import com.northgate.simple.identity.base.interfaces.RefreshSessionTaskInterface;
import com.northgate.simple.identity.base.marshaller.SessionMarshaller;
import com.northgate.simple.shared.web.Actor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Session endpoints of the main backend: the refresh token lives in an HttpOnly cookie. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginTaskInterface login;
    private final RefreshSessionTaskInterface refresh;
    private final ChangePasswordTaskInterface changePassword;
    private final IssueTemporaryPasswordTaskInterface temporaryPassword;
    private final GetCurrentUserTaskInterface currentUser;
    private final RefreshCookie cookie;

    public AuthController(LoginTaskInterface login, RefreshSessionTaskInterface refresh,
            ChangePasswordTaskInterface changePassword, IssueTemporaryPasswordTaskInterface temporaryPassword,
            GetCurrentUserTaskInterface currentUser, RefreshCookie cookie) {
        this.login = login;
        this.refresh = refresh;
        this.changePassword = changePassword;
        this.temporaryPassword = temporaryPassword;
        this.currentUser = currentUser;
        this.cookie = cookie;
    }

    /** Sets the XSRF-TOKEN cookie that login, refresh and logout must echo in X-XSRF-TOKEN. */
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        var tokens = login.execute(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.create(tokens.refreshToken(), tokens.sessionExpiresAt()))
                .body(SessionMarshaller.toLogin(tokens));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshTokenResponse> refresh(HttpServletRequest request) {
        var tokens = refresh.execute(cookie.read(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.create(tokens.refreshToken(), tokens.sessionExpiresAt()))
                .body(SessionMarshaller.toRefresh(tokens));
    }

    /** Stateless tokens: logging out clears the cookie; the token itself just expires. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.clear()).build();
    }

    @GetMapping("/me")
    public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return currentUser.execute(Actor.of(jwt));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        changePassword.execute(Actor.of(jwt), request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/temporary-password")
    public ResponseEntity<TemporaryPasswordRecipientResponse> temporaryPassword(
            @RequestHeader(name = "X-Service-Key", required = false) String serviceKey,
            @Valid @RequestBody IssueTemporaryPasswordRequest request) {
        return temporaryPassword.execute(serviceKey, request)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
