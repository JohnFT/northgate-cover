package com.northgate.insurance.platform.internal.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.platform.internal.adapters.out.messaging.serialization.JsonIntegrationEventSerializer;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class MessagingSerializationConfiguration {

    @Bean
    IntegrationEventSerializerInterface integrationEventSerializer() {

        JsonMapper objectMapper = JsonMapper.builder()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();

        return new JsonIntegrationEventSerializer(objectMapper);
    }
}