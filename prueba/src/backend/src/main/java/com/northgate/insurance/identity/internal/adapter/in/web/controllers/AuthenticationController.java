package com.northgate.insurance.identity.internal.adapter.in.web.controllers;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.internal.adapter.in.web.cookies.RefreshTokenCookieService;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.requests.ChangePasswordRequest;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.requests.IssueTemporaryPasswordRequest;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.TemporaryPasswordRecipientResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.security.ServiceKeyVerifier;
import com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword.IssueTemporaryPasswordCommand;
import com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword.IssueTemporaryPasswordCommandHandler;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.requests.LoginRequest;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.CurrentUserResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.LoginResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.dto.responses.RefreshTokenResponse;
import com.northgate.insurance.identity.internal.adapter.in.web.mappers.AuthenticationResponseMapper;
import com.northgate.insurance.identity.internal.application.commands.authenticate.AuthenticationCommand;
import com.northgate.insurance.identity.internal.application.commands.authenticate.AuthenticationCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.changepassword.ChangePasswordCommand;
import com.northgate.insurance.identity.internal.application.commands.changepassword.ChangePasswordCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.logout.LogoutCommand;
import com.northgate.insurance.identity.internal.application.commands.logout.LogoutCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.refreshtoken.RefreshTokenCommand;
import com.northgate.insurance.identity.internal.application.commands.refreshtoken.RefreshTokenCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.refreshtoken.RefreshTokenResult;
import com.northgate.insurance.identity.internal.application.models.AuthenticationTokenResult;
import com.northgate.insurance.identity.internal.application.models.RefreshToken;
import com.northgate.insurance.identity.internal.application.ports.CurrentSessionProviderInterface;
import com.northgate.insurance.identity.internal.application.queries.getcurrentuser.GetCurrentUserQuery;
import com.northgate.insurance.identity.internal.application.queries.getcurrentuser.GetCurrentUserQueryHandler;
import com.northgate.insurance.platform.api.interfaces.EventProcessingContextResolverInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

        private final AuthenticationCommandHandler authenticationHandler;
        private final LogoutCommandHandler logoutHandler;
        private final AuthenticationResponseMapper responseMapper;
        private final CurrentActorProviderInterface currentActorProvider;
        private final GetCurrentUserQueryHandler getCurrentUserQueryHandler;
        private final CurrentSessionProviderInterface currentSessionProvider;
        private final RefreshTokenCookieService refreshTokenCookieService;

        private final CsrfTokenRepository csrfTokenRepository;

        private final EventProcessingContextResolverInterface contextResolver;
        private final RefreshTokenCommandHandler refreshTokenHandler;
        private final ChangePasswordCommandHandler changePasswordCommandHandler;
        private final IssueTemporaryPasswordCommandHandler issueTemporaryPasswordHandler;
        private final ServiceKeyVerifier serviceKeyVerifier;

        public AuthenticationController(
                        AuthenticationCommandHandler authenticationHandler,
                        AuthenticationResponseMapper responseMapper,
                        RefreshTokenCookieService refreshTokenCookieService,
                        CsrfTokenRepository csrfTokenRepository,
                        RefreshTokenCommandHandler refreshTokenHandler,
                        EventProcessingContextResolverInterface contextResolver,
                        CurrentActorProviderInterface currentActorProvider,
                        GetCurrentUserQueryHandler getCurrentUserQueryHandler,
                        LogoutCommandHandler logoutHandler,
                        ChangePasswordCommandHandler changePasswordCommandHandler,
                        CurrentSessionProviderInterface currentSessionProvider,
                        IssueTemporaryPasswordCommandHandler issueTemporaryPasswordHandler,
                        ServiceKeyVerifier serviceKeyVerifier) {

                this.authenticationHandler = authenticationHandler;
                this.responseMapper = responseMapper;
                this.refreshTokenCookieService = refreshTokenCookieService;
                this.csrfTokenRepository = csrfTokenRepository;
                this.contextResolver = contextResolver;
                this.refreshTokenHandler = refreshTokenHandler;
                this.logoutHandler = logoutHandler;
                this.currentActorProvider = currentActorProvider;
                this.getCurrentUserQueryHandler = getCurrentUserQueryHandler;
                this.changePasswordCommandHandler = changePasswordCommandHandler;
                this.currentSessionProvider = currentSessionProvider;
                this.issueTemporaryPasswordHandler = issueTemporaryPasswordHandler;
                this.serviceKeyVerifier = serviceKeyVerifier;
        }

        @Operation(summary = "Log in", description = "Authenticates with username (or email) and password. A pending temporary password is accepted too: it then becomes the password, other sessions are revoked and passwordChangeRequired is true. Returns the access token in the body and sets the refresh token as an HttpOnly cookie (SameSite=Strict, Secure by default, path /api/auth); the refresh token never appears in the body. Requires the X-XSRF-TOKEN header from GET /api/auth/csrf. Failed attempts return the same generic error.")
        @ApiResponse(responseCode = "200", description = "Authenticated")
        @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
        @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
        @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
        @PostMapping("/login")
        public ResponseEntity<LoginResponse> login(
                        @Valid @RequestBody LoginRequest request,
                        HttpServletRequest servletRequest,
                        HttpServletResponse servletResponse) {

                var command = new AuthenticationCommand(
                                request.username(),
                                request.password());

                var context = contextResolver.resolve();

                var result = authenticationHandler
                                .handle(command, context)
                                .orElseThrow(() -> new BusinessException(
                                                ErrorCode.AUTHENTICATION_FAILED,
                                                "Authentication failed"));

                var refreshCookie = refreshTokenCookieService.create(
                                result.refreshToken(),
                                result.refreshTokenExpiresAt());

                var response = responseMapper.toLoginResponse(result);

                csrfTokenRepository.saveToken(
                                null,
                                servletRequest,
                                servletResponse);

                return ResponseEntity
                                .ok()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .header(
                                                HttpHeaders.SET_COOKIE,
                                                refreshCookie.toString())
                                .body(response);
        }

        @Operation(summary = "Refresh the access token", description = "Rotates the refresh token cookie and returns a new access token. Requires the X-XSRF-TOKEN header. Presenting an already rotated refresh token is treated as theft: the session is revoked. Every refresh failure returns the same generic 401 AUTHENTICATION_FAILED.")
        @ApiResponse(responseCode = "200", description = "Token rotated")
        @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
        @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
        @PostMapping("/refresh")
        public ResponseEntity<RefreshTokenResponse> refresh(
                        @CookieValue(name = "${northgate.identity.cookie.name:northgate_refresh}", required = false) String rawRefreshToken,
                        HttpServletResponse servletResponse) {

                if (rawRefreshToken == null || rawRefreshToken.isBlank()) {

                        return handleRefreshFailure(servletResponse);
                }

                RefreshToken refreshToken;

                try {

                        refreshToken = new RefreshToken(rawRefreshToken);

                } catch (IllegalArgumentException exception) {

                        return handleRefreshFailure(servletResponse);
                }

                var command = new RefreshTokenCommand(refreshToken);

                var context = contextResolver.resolve();

                var result = refreshTokenHandler.handle(
                                command,
                                context);

                return switch (result) {

                        case RefreshTokenResult.Success success ->
                                handleRefreshSuccess(success.tokens());

                        case RefreshTokenResult.InvalidToken ignored ->
                                handleRefreshFailure(servletResponse);

                        case RefreshTokenResult.ReuseDetected ignored ->
                                handleRefreshFailure(servletResponse);
                };
        }

        @Operation(summary = "Log out", description = "Revokes the session of the refresh token cookie (if any) and clears the cookie. Requires the X-XSRF-TOKEN header.")
        @ApiResponse(responseCode = "204", description = "Logged out")
        @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
        @PostMapping("/logout")
        public ResponseEntity<Void> logout(
                        HttpServletRequest servletRequest,
                        HttpServletResponse servletResponse) {

                var refreshToken = refreshTokenCookieService.extract(servletRequest);

                if (refreshToken.isPresent()) {

                        var command = new LogoutCommand(
                                        refreshToken.get());

                        var context = contextResolver.resolve();

                        logoutHandler.handle(command, context);
                }

                csrfTokenRepository.saveToken(
                                null,
                                servletRequest,
                                servletResponse);

                return ResponseEntity
                                .noContent()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .header(
                                                HttpHeaders.SET_COOKIE,
                                                refreshTokenCookieService.clear().toString())
                                .build();
        }

        private ResponseEntity<RefreshTokenResponse> handleRefreshFailure(
                        HttpServletResponse servletResponse) {

                var expiredCookie = refreshTokenCookieService.clear();

                servletResponse.addHeader(
                                HttpHeaders.SET_COOKIE,
                                expiredCookie.toString());

                servletResponse.setHeader(
                                HttpHeaders.CACHE_CONTROL,
                                "no-store");

                throw new BusinessException(
                                ErrorCode.AUTHENTICATION_FAILED,
                                "Authentication failed");
        }

        private ResponseEntity<RefreshTokenResponse> handleRefreshSuccess(
                        AuthenticationTokenResult result) {

                var refreshCookie = refreshTokenCookieService.create(
                                result.refreshToken(),
                                result.refreshTokenExpiresAt());

                var response = responseMapper.toRefreshTokenResponse(result);

                return ResponseEntity
                                .ok()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .header(
                                                HttpHeaders.SET_COOKIE,
                                                refreshCookie.toString())
                                .body(response);
        }

        @Operation(summary = "Issue a temporary password (BFF only)", description = "For a forgotten password. Called only by the BFF with the X-Service-Key shared secret: it generates the temporary password, stores it here and emails it. The current password keeps working until the user signs in with the temporary one, which then must be changed. Returns the recipient, or 204 when nothing must be sent (unknown login, inactive user, no email, or a temporary password issued less than a minute ago). The BFF must answer the browser the same way in both cases.")
        @ApiResponse(responseCode = "200", description = "Temporary password stored; send it to this recipient")
        @ApiResponse(responseCode = "204", description = "Nothing to send")
        @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
        @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
        @PostMapping("/temporary-password")
        public ResponseEntity<TemporaryPasswordRecipientResponse> issueTemporaryPassword(
                        @Parameter(in = ParameterIn.HEADER, name = ServiceKeyVerifier.HEADER, required = true, description = "Shared secret of the BFF")
                        @RequestHeader(name = ServiceKeyVerifier.HEADER, required = false) String serviceKey,
                        @Valid @RequestBody IssueTemporaryPasswordRequest request) {

                serviceKeyVerifier.verify(serviceKey);

                var command = new IssueTemporaryPasswordCommand(
                                request.login(),
                                request.temporaryPassword());

                var recipient = issueTemporaryPasswordHandler.handle(
                                command,
                                contextResolver.resolve());

                if (recipient.isEmpty()) {
                        return ResponseEntity
                                        .noContent()
                                        .cacheControl(CacheControl.noStore())
                                        .build();
                }

                var value = recipient.get();

                return ResponseEntity
                                .ok()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .body(new TemporaryPasswordRecipientResponse(
                                                value.email(),
                                                value.firstName(),
                                                value.lastName(),
                                                value.expiresAt()));
        }

        @SecurityRequirement(name = "bearerAuth")
        @Operation(summary = "Current user", description = "Profile, roles and effective permissions of the authenticated user. Use it to drive UI visibility; the server still authorizes every request.")
        @ApiResponse(responseCode = "200", description = "Current user")
        @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
        @GetMapping("/me")
        public ResponseEntity<CurrentUserResponse> me() {

                var userId = currentActorProvider.requireCurrentActor();

                var query = new GetCurrentUserQuery(userId);

                var information = getCurrentUserQueryHandler.handle(query);

                var response = responseMapper.toCurrentUserResponse(information);

                return ResponseEntity
                                .ok()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .body(response);
        }

        @SecurityRequirement(name = "bearerAuth")
        @Operation(summary = "Change password", description = "Changes the password of the authenticated user, revokes the user's sessions and clears the refresh cookie; the client must log in again. After signing in with a temporary password, currentPassword is the temporary password.")
        @ApiResponse(responseCode = "204", description = "Password changed")
        @ApiResponse(responseCode = "400", ref = "#/components/responses/BadRequest")
        @ApiResponse(responseCode = "401", ref = "#/components/responses/Unauthorized")
        @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
        @PostMapping("/change-password")
        public ResponseEntity<Void> changePassword(
                        @Valid @RequestBody ChangePasswordRequest request,
                        HttpServletRequest servletRequest,
                        HttpServletResponse servletResponse) {

                var userId = currentActorProvider.requireCurrentActor();
                var sessionId = currentSessionProvider.requireCurrentSession();
                var command = new ChangePasswordCommand(
                                userId,
                                sessionId,
                                request.currentPassword(),
                                request.newPassword());

                var context = contextResolver.resolve();

                changePasswordCommandHandler.handle(command, context);

                servletResponse.addHeader(
                                HttpHeaders.SET_COOKIE,
                                refreshTokenCookieService.clear().toString());

                csrfTokenRepository.saveToken(
                                null,
                                servletRequest,
                                servletResponse);

                return ResponseEntity
                                .noContent()
                                .cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.PRAGMA, "no-cache")
                                .build();
        }

}