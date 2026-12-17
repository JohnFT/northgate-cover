package com.northgate.insurance.support;

import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.northgate.insurance.support.TestUsers.TestUser;

/** Thin HTTP client over MockMvc that follows the real browser flow. */
public final class ApiClient {

    public static final String CSRF_COOKIE = "XSRF-TOKEN";

    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private final MockMvc mvc;

    private final ObjectMapper json;

    public ApiClient(MockMvc mvc, ObjectMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    /** Result of a login: the bearer token and the HttpOnly refresh cookie. */
    public record Session(String accessToken, Cookie refreshCookie, JsonNode body) {
    }

    public Cookie csrfCookie() throws Exception {
        var response = mvc.perform(MockMvcRequestBuilders.get("/api/auth/csrf")).andReturn().getResponse();
        Cookie cookie = response.getCookie(CSRF_COOKIE);
        if (cookie == null) {
            throw new IllegalStateException("No CSRF cookie issued");
        }
        return cookie;
    }

    public MockHttpServletResponse loginResponse(String username, String password) throws Exception {
        Cookie csrf = csrfCookie();
        return mvc.perform(post("/api/auth/login")
                .cookie(csrf)
                .header(CSRF_HEADER, csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", username, "password", password))))
                .andReturn().getResponse();
    }

    public Session login(TestUser user) throws Exception {
        var response = loginResponse(user.username(), user.password());
        if (response.getStatus() != 200) {
            throw new IllegalStateException("Login failed: " + response.getStatus() + " "
                    + response.getContentAsString());
        }
        JsonNode body = json.readTree(response.getContentAsString());
        return new Session(body.get("accessToken").asString(), refreshCookieOf(response), body);
    }

    public MockHttpServletResponse refresh(Cookie refreshCookie) throws Exception {
        Cookie csrf = csrfCookie();
        var request = post("/api/auth/refresh").cookie(csrf).header(CSRF_HEADER, csrf.getValue());
        if (refreshCookie != null) {
            request.cookie(refreshCookie);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    public static Cookie refreshCookieOf(MockHttpServletResponse response) {
        return response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith("northgate_refresh="))
                .findFirst()
                .map(header -> new Cookie("northgate_refresh",
                        header.substring("northgate_refresh=".length(), header.indexOf(';'))))
                .orElse(null);
    }

    public MockHttpServletResponse command(String token, String path, Object body, UUID idempotencyKey)
            throws Exception {

        MockHttpServletRequestBuilder request = post(path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));

        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey.toString());
        }

        return mvc.perform(request).andReturn().getResponse();
    }

    public MockHttpServletResponse get(String token, String path) throws Exception {
        var request = MockMvcRequestBuilders.get(path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    public JsonNode read(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString());
    }
}
