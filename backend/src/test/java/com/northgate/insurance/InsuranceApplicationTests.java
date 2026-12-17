package com.northgate.insurance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.context.ApplicationContext;

import com.northgate.insurance.platform.internal.application.services.messaging.OutboxPublisherService;
import com.northgate.insurance.support.ApplicationIntegrationTest;

/**
 * The application starts against isolated PostgreSQL and RabbitMQ
 * containers, Flyway migrates the empty database and Hibernate validates the
 * mappings. Messaging stays off by default.
 */
class InsuranceApplicationTests extends ApplicationIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context).isNotNull();
    }

    @Test
    void outboxPublisherAndProjectionConsumersAreDisabledByDefault() {
        assertThat(context.getBeanNamesForType(OutboxPublisherService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SimpleMessageListenerContainer.class)).isEmpty();
    }
}
