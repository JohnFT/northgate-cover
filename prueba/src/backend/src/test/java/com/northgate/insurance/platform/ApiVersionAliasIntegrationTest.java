package com.northgate.insurance.platform;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import com.northgate.insurance.support.ApiClient;
import com.northgate.insurance.support.ApplicationIntegrationTest;
import com.northgate.insurance.support.TestUsers;

import tools.jackson.databind.ObjectMapper;

/** /api/v1 is the same contract as /api, with the same security. */
class ApiVersionAliasIntegrationTest extends ApplicationIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    ApplicationContext context;

    @Test
    void versionOneServesTheSameContract() throws Exception {
        var api = new ApiClient(mvc, json);
        String token = api.login(TestUsers.administrator(context)).accessToken();

        var unversioned = api.get(token, "/api/quotes/markets");
        var versioned = api.get(token, "/api/v1/quotes/markets");
        assertThat(versioned.getStatus()).isEqualTo(200);
        assertThat(versioned.getContentAsString()).isEqualTo(unversioned.getContentAsString());

        assertThat(api.get(null, "/api/v1/quotes/markets").getStatus()).isEqualTo(401);
    }
}
