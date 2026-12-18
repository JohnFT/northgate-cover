package com.northgate.insurance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.IsolatedInfrastructure;

import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/**
 * An administrator creates a user with roles; the user signs in with their
 * identification number and must choose a password first.
 */
class UserCreationFlowTest extends ApplicationIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicationContext context;

    @Test
    void theNewUserSignsInWithTheIdNumberAndMustChangeIt() throws Exception {

        var api = new ApiClient(mvc, json);
        var admin = api.login(TestUsers.create(context, Role.ADMIN));
        var request = newUser(List.of("AGENT", "RISK_ANALYST"));
        var key = UUID.randomUUID();

        var created = api.command(admin.accessToken(), "/api/users", request, key);
        assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
        var body = api.read(created);
        assertThat(body.get("username").asString()).isEqualTo(request.get("username"));
        assertThat(body.get("email").asString()).isEqualTo(request.get("email").toString().toLowerCase());
        assertThat(body.has("initialPasswordExpiresAt")).isTrue();
        assertThat(created.getHeader(HttpHeaders.LOCATION)).startsWith("/api/users/");
        assertThat(created.getContentAsString()).doesNotContain(request.get("idNumber").toString());

        // A retry with the same key replays the response
        var replay = api.command(admin.accessToken(), "/api/users", request, key);
        assertThat(replay.getStatus()).isEqualTo(201);
        assertThat(replay.getHeader("Idempotency-Replayed")).isEqualTo("true");

        // First sign-in with the identification number: restricted session
        var login = api.loginResponse(request.get("email").toString(), request.get("idNumber").toString());
        assertThat(login.getStatus()).isEqualTo(200);
        var session = api.read(login);
        assertThat(session.get("passwordChangeRequired").asBoolean()).isTrue();
        String restricted = session.get("accessToken").asString();
        assertThat(api.get(restricted, "/api/quotes").getStatus()).isEqualTo(403);

        String chosen = "chosen-" + UUID.randomUUID();
        var change = api.command(restricted, "/api/auth/change-password",
                Map.of("currentPassword", request.get("idNumber"), "newPassword", chosen), null);
        assertThat(change.getStatus()).as(change.getContentAsString()).isEqualTo(204);

        // Agent and analyst permissions together
        var after = api.read(api.loginResponse(request.get("username").toString(), chosen));
        var me = api.read(api.get(after.get("accessToken").asString(), "/api/auth/me"));
        assertThat(me.get("permissions").toString())
                .contains("POLICY_ISSUE", "QUOTE_APPROVE")
                .doesNotContain("USER_CREATE");
        assertThat(api.loginResponse(request.get("username").toString(), request.get("idNumber").toString())
                .getStatus()).isEqualTo(401);
    }

    @Test
    void forgotPasswordWorksRightAfterCreationAndReplacesTheIdNumber() throws Exception {

        var api = new ApiClient(mvc, json);
        var admin = api.login(TestUsers.create(context, Role.ADMIN));
        var request = newUser(List.of("AGENT"));
        assertThat(api.command(admin.accessToken(), "/api/users", request, UUID.randomUUID()).getStatus())
                .isEqualTo(201);

        String temporary = "tmp-" + UUID.randomUUID();
        var issued = mvc.perform(post("/api/auth/temporary-password")
                .header("X-Service-Key", IsolatedInfrastructure.SERVICE_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login", request.get("username"), "temporaryPassword", temporary))))
                .andReturn().getResponse();
        assertThat(issued.getStatus()).isEqualTo(200);

        assertThat(api.loginResponse(request.get("username").toString(), request.get("idNumber").toString())
                .getStatus()).isEqualTo(401);
        assertThat(api.loginResponse(request.get("username").toString(), temporary).getStatus()).isEqualTo(200);
    }

    @Test
    void aTakenUsernameEmailOrIdNumberIsAConflict() throws Exception {

        var api = new ApiClient(mvc, json);
        var admin = api.login(TestUsers.create(context, Role.ADMIN));
        var first = newUser(List.of("AGENT"));
        assertThat(api.command(admin.accessToken(), "/api/users", first, UUID.randomUUID()).getStatus())
                .isEqualTo(201);

        for (String field : List.of("username", "email", "idNumber")) {
            var again = newUser(List.of("AGENT"));
            again.put(field, first.get(field));

            var response = api.command(admin.accessToken(), "/api/users", again, UUID.randomUUID());
            assertThat(response.getStatus()).as(field).isEqualTo(409);
            assertThat(api.read(response).get("code").asString()).isEqualTo("USER_ALREADY_EXISTS");
        }
    }

    @Test
    void onlyUserAdministratorsCreateUsersOrSeeRoles() throws Exception {

        var api = new ApiClient(mvc, json);
        var agent = api.login(TestUsers.create(context, Role.AGENT));

        assertThat(api.command(agent.accessToken(), "/api/users", newUser(List.of("AGENT")), UUID.randomUUID())
                .getStatus()).isEqualTo(403);
        assertThat(api.get(agent.accessToken(), "/api/roles").getStatus()).isEqualTo(403);

        var admin = api.login(TestUsers.create(context, Role.ADMIN));
        var roles = api.read(api.get(admin.accessToken(), "/api/roles"));
        assertThat(roles.size()).isEqualTo(Role.values().length);
        assertThat(roles.toString()).contains("RISK_ANALYST", "QUOTE_APPROVE");
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {

        var api = new ApiClient(mvc, json);
        var admin = api.login(TestUsers.create(context, Role.ADMIN));

        var noRoles = newUser(List.of());
        assertThat(api.command(admin.accessToken(), "/api/users", noRoles, UUID.randomUUID()).getStatus())
                .isEqualTo(400);

        var noType = newUser(List.of("AGENT"));
        noType.remove("idType");
        assertThat(api.command(admin.accessToken(), "/api/users", noType, UUID.randomUUID()).getStatus())
                .isEqualTo(400);

        var unknownType = newUser(List.of("AGENT"));
        unknownType.put("idType", "DNI");
        assertThat(api.command(admin.accessToken(), "/api/users", unknownType, UUID.randomUUID()).getStatus())
                .isEqualTo(400);

        var badEmail = newUser(List.of("AGENT"));
        badEmail.put("email", "not-an-email");
        assertThat(api.command(admin.accessToken(), "/api/users", badEmail, UUID.randomUUID()).getStatus())
                .isEqualTo(400);
    }

    private static Map<String, Object> newUser(List<String> roles) {

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var user = new HashMap<String, Object>();
        user.put("username", "new." + suffix);
        user.put("email", "New." + suffix + "@Example.test");
        user.put("firstName", "Nueva");
        user.put("lastName", "Persona");
        user.put("idType", "CC");
        user.put("idNumber", "ID" + suffix);
        user.put("roles", roles);
        return user;
    }
}
