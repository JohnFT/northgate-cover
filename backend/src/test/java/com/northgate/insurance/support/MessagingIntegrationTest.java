package com.northgate.insurance.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base class of tests that need the complete asynchronous pipeline: outbox
 * publisher and projection consumers enabled against the RabbitMQ container,
 * with short intervals. Also enables the OpenAPI documents and Swagger UI.
 * Uses its own database ({@code northgate_messaging}).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "northgate.platform.messaging.publisher.enabled=true",
        "northgate.platform.messaging.publisher.polling-interval=100ms",
        "northgate.platform.messaging.publisher.initial-retry-delay=200ms",
        "northgate.platform.messaging.publisher.max-retry-delay=1s",
        "northgate.platform.messaging.publisher.max-attempts=3",
        "northgate.platform.messaging.publisher.confirm-timeout=2s",
        "northgate.platform.messaging.publisher.lease-duration=15s",
        "northgate.projection.consumers.enabled=true",
        "northgate.projection.consumers.initial-backoff=50ms",
        "northgate.projection.consumers.max-backoff=200ms",
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=true" })
@AutoConfigureMockMvc
public abstract class MessagingIntegrationTest {

    @DynamicPropertySource
    static void isolatedInfrastructure(DynamicPropertyRegistry registry) {
        IsolatedInfrastructure.register(registry, "northgate_messaging");
    }
}
