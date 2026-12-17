package com.northgate.insurance.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base class of full application context tests. All subclasses share one
 * cached context (same configuration) backed by {@link IsolatedInfrastructure}.
 * The outbox publisher and the projection consumers keep their production
 * defaults (disabled); tests that need them enable them explicitly.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public abstract class ApplicationIntegrationTest {

    @DynamicPropertySource
    static void isolatedInfrastructure(DynamicPropertyRegistry registry) {
        IsolatedInfrastructure.register(registry);
    }
}
