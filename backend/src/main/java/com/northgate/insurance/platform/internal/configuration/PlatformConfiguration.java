package com.northgate.insurance.platform.internal.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.AuditRepositoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxRepositoryAdapter;
import com.northgate.insurance.platform.internal.events.TransactionalEventProcessor;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.messaging.OutboxRepositoryInterface;

import jakarta.persistence.EntityManager;

@Configuration(proxyBeanMethods = false)
public class PlatformConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AuditRepositoryInterface auditRepository(EntityManager entityManager) {
        return new AuditRepositoryAdapter(entityManager);
    }

    @Bean
    EventProcessorInterface eventProcessor(AuditRepositoryInterface auditRepository,
            OutboxRepositoryInterface outboxRepository) {
        return new TransactionalEventProcessor(auditRepository, outboxRepository);
    }

    @Bean
    OutboxRepositoryInterface outboxRepository(
            EntityManager entityManager) {
        return new OutboxRepositoryAdapter(entityManager);
    }
}