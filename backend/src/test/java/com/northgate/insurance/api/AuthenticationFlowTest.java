package com.northgate.insurance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/** Scenario E: login, refresh rotation, reuse detection, logout, CSRF. */
class AuthenticationFlowTest extends ApplicationIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Test
    void refreshTokenRotatesAndReuseRevokesTheSession() throws Exception {

        var api = new ApiClient(mvc, json);
        var user = TestUsers.create(context, Role.AGENT);

        var loginResponse = api.loginResponse(user.username(), user.password());
        assertThat(loginResponse.getStatus()).isEqualTo(200);
        assertThat(loginResponse.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");

        // The refresh token is only in an HttpOnly cookie, never in the body
        String setCookie = loginResponse.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith("northgate_refresh=")).findFirst().orElseThrow();
        assertThat(setCookie).contains("HttpOnly").contains("Path=/api/auth").contains("SameSite=Strict");
        var body = api.read(loginResponse);
        assertThat(body.has("refreshToken")).isFalse();
        assertThat(loginResponse.getContentAsString()).doesNotContain(ApiClient.refreshCookieOf(loginResponse)
                .getValue());

        var first = ApiClient.refreshCookieOf(loginResponse);
        String accessToken = body.get("accessToken").asString();
        assertThat(api.get(accessToken, "/api/auth/me").getStatus()).isEqualTo(200);

        // Rotation
        var rotated = api.refresh(first);
        assertThat(rotated.getStatus()).isEqualTo(200);
        var second = ApiClient.refreshCookieOf(rotated);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // Reuse of the consumed token: generic 401 (no detail disclosed), and
        // the whole session is revoked, so the legitimate rotated token dies too
        var reuse = api.refresh(first);
        assertThat(reuse.getStatus()).isEqualTo(401);
        assertThat(api.read(reuse).get("code").asString()).isEqualTo("AUTHENTICATION_FAILED");
        assertThat(reuse.getHeaders(HttpHeaders.SET_COOKIE)).anyMatch(cookie ->
                cookie.startsWith("northgate_refresh=") && cookie.contains("Max-Age=0"));

        assertThat(api.refresh(second).getStatus()).isEqualTo(401);
    }

    @Test
    void cookieEndpointsRequireCsrfAndCredentialsAreNotEnumerable() throws Exception {

        var api = new ApiClient(mvc, json);
        var user = TestUsers.create(context, Role.AGENT);

        var withoutCsrf = mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", user.username(), "password", user.password()))))
                .andReturn().getResponse();
        assertThat(withoutCsrf.getStatus()).isEqualTo(403);

        var wrongPassword = api.loginResponse(user.username(), user.password() + "x");
        var unknownUser = api.loginResponse("unknown-" + user.username(), user.password());
        assertThat(wrongPassword.getStatus()).isEqualTo(401);
        assertThat(unknownUser.getStatus()).isEqualTo(401);
        assertThat(api.read(wrongPassword).get("detail").asString())
                .isEqualTo(api.read(unknownUser).get("detail").asString());
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {

        var api = new ApiClient(mvc, json);
        var session = api.login(TestUsers.create(context, Role.AGENT));

        var csrf = api.csrfCookie();
        var logout = mvc.perform(post("/api/auth/logout")
                .cookie(csrf, session.refreshCookie())
                .header(ApiClient.CSRF_HEADER, csrf.getValue()))
                .andReturn().getResponse();
        assertThat(logout.getStatus()).isEqualTo(204);

        assertThat(api.refresh(session.refreshCookie()).getStatus()).isEqualTo(401);
    }
}
