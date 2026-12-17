package com.northgate.insurance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.IsolatedInfrastructure;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/**
 * Login by email, and the forgotten-password flow: the BFF issues a temporary
 * password with its service key, the user signs in with it and must change it
 * before doing anything else.
 */
class PasswordResetFlowTest extends ApplicationIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Test
    void usersSignInWithTheirUsernameOrTheirEmailInAnyCase() throws Exception {

        var api = new ApiClient(mvc, json);
        var user = TestUsers.create(context, Role.AGENT);

        assertThat(api.loginResponse(user.username(), user.password()).getStatus()).isEqualTo(200);
        assertThat(api.loginResponse(user.email(), user.password()).getStatus()).isEqualTo(200);
        assertThat(api.loginResponse("  " + user.email().toUpperCase(Locale.ROOT) + " ", user.password())
                .getStatus()).isEqualTo(200);

        var session = api.login(user);
        var me = api.read(api.get(session.accessToken(), "/api/auth/me"));
        assertThat(me.get("email").asString()).isEqualTo(user.email().toLowerCase(Locale.ROOT));
        assertThat(me.get("passwordChangeRequired").asBoolean()).isFalse();
    }

    @Test
    void theTemporaryPasswordMustBeChangedBeforeAnythingElse() throws Exception {

        var api = new ApiClient(mvc, json);
        var user = TestUsers.create(context, Role.AGENT);
        var before = api.login(user);
        String temporary = temporaryPassword();

        // Issued by the BFF; the response tells it where to send the password
        var issued = issue(user.email(), temporary, IsolatedInfrastructure.SERVICE_KEY);
        assertThat(issued.getStatus()).isEqualTo(200);
        assertThat(issued.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        var recipient = api.read(issued);
        assertThat(recipient.get("email").asString()).isEqualTo(user.email().toLowerCase(Locale.ROOT));
        assertThat(recipient.get("firstName").asString()).isEqualTo("Test");
        assertThat(recipient.has("expiresAt")).isTrue();
        assertThat(issued.getContentAsString()).doesNotContain(temporary);

        // The current password keeps working, and its sessions too
        assertThat(api.loginResponse(user.username(), user.password()).getStatus()).isEqualTo(200);
        assertThat(api.get(before.accessToken(), "/api/auth/me").getStatus()).isEqualTo(200);

        // Signing in with the temporary password: must change it
        var login = api.loginResponse(user.username(), temporary);
        assertThat(login.getStatus()).isEqualTo(200);
        var body = api.read(login);
        assertThat(body.get("passwordChangeRequired").asBoolean()).isTrue();
        String restricted = body.get("accessToken").asString();

        // The previous password and its sessions are gone
        assertThat(api.loginResponse(user.username(), user.password()).getStatus()).isEqualTo(401);
        assertThat(api.get(before.accessToken(), "/api/auth/me").getStatus()).isEqualTo(401);

        // Only /me and change-password are reachable
        var me = api.read(api.get(restricted, "/api/auth/me"));
        assertThat(me.get("passwordChangeRequired").asBoolean()).isTrue();

        var blocked = api.get(restricted, "/api/quotes");
        assertThat(blocked.getStatus()).isEqualTo(403);
        assertThat(api.read(blocked).get("code").asString()).isEqualTo("PASSWORD_CHANGE_REQUIRED");

        String chosen = temporaryPassword();
        var change = api.command(restricted, "/api/auth/change-password",
                Map.of("currentPassword", temporary, "newPassword", chosen), null);
        assertThat(change.getStatus()).as(change.getContentAsString()).isEqualTo(204);

        // A normal session afterwards; the temporary password is spent
        var after = api.read(api.loginResponse(user.email(), chosen));
        assertThat(after.get("passwordChangeRequired").asBoolean()).isFalse();
        assertThat(api.get(after.get("accessToken").asString(), "/api/quotes").getStatus()).isNotEqualTo(403);
        assertThat(api.loginResponse(user.username(), temporary).getStatus()).isEqualTo(401);
    }

    @Test
    void onlyTheBffCanIssueTemporaryPasswords() throws Exception {

        var user = TestUsers.create(context, Role.AGENT);

        var missing = issue(user.username(), temporaryPassword(), null);
        assertThat(missing.getStatus()).isEqualTo(403);

        var wrong = issue(user.username(), temporaryPassword(), IsolatedInfrastructure.SERVICE_KEY + "x");
        assertThat(wrong.getStatus()).isEqualTo(403);
    }

    @Test
    void nothingIsSentForUnknownUsersOrTooSoonAfterThePreviousOne() throws Exception {

        var user = TestUsers.create(context, Role.AGENT);

        assertThat(issue("unknown-" + UUID.randomUUID(), temporaryPassword(), IsolatedInfrastructure.SERVICE_KEY)
                .getStatus()).isEqualTo(204);

        assertThat(issue(user.username(), temporaryPassword(), IsolatedInfrastructure.SERVICE_KEY)
                .getStatus()).isEqualTo(200);

        // Within the reissue interval: no new password, nothing to send
        assertThat(issue(user.username(), temporaryPassword(), IsolatedInfrastructure.SERVICE_KEY)
                .getStatus()).isEqualTo(204);
    }

    @Test
    void theGeneratedPasswordMustSatisfyThePolicy() throws Exception {

        var user = TestUsers.create(context, Role.AGENT);

        var response = issue(user.username(), "short", IsolatedInfrastructure.SERVICE_KEY);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(new ApiClient(mvc, json).read(response).get("code").asString())
                .isEqualTo("PASSWORD_POLICY_VIOLATION");
    }

    private MockHttpServletResponse issue(String login, String temporaryPassword, String serviceKey)
            throws Exception {

        var request = post("/api/auth/temporary-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login", login, "temporaryPassword", temporaryPassword)));

        if (serviceKey != null) {
            request.header("X-Service-Key", serviceKey);
        }

        return mvc.perform(request).andReturn().getResponse();
    }

    private static String temporaryPassword() {
        return "tmp-" + UUID.randomUUID();
    }
}
