package com.northgate.insurance.platform.internal.configuration;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

import com.northgate.insurance.platform.api.interfaces.EventProcessingContextResolverInterface;
import com.northgate.insurance.platform.api.interfaces.IdempotencyExecutorInterface;
import com.northgate.insurance.platform.internal.adapters.in.scheduling.IdempotencyCleanupScheduler;
import com.northgate.insurance.platform.internal.adapters.in.web.resolvers.EventProcessingContextResolver;
import com.northgate.insurance.platform.internal.adapters.out.hashing.RequestFingerprintGenerator;
import com.northgate.insurance.platform.internal.adapters.out.persistence.OutboxPublicationRepositoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.persistence.idempotency.IdempotencyRepositoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.AuditRepositoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxJpaRepository;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxRepositoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.serialization.JsonSerializerAdapter;
import com.northgate.insurance.platform.internal.application.ports.IdempotencyRepositoryInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.platform.internal.application.ports.RequestFingerprintGeneratorInterface;
import com.northgate.insurance.platform.internal.application.services.idempotency.IdempotencyCleanupService;
import com.northgate.insurance.platform.internal.application.services.idempotency.IdempotencyExecutor;
import com.northgate.insurance.platform.internal.events.TransactionalEventProcessor;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;
import com.northgate.insurance.shared.messaging.OutboxRepositoryInterface;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ IdempotencyProperties.class,
        MessagingProperties.class })
@EnableScheduling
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

    @Bean
    JsonSerializerInterface jsonSerialize(ObjectMapper objectMapper) {
        return new JsonSerializerAdapter(objectMapper);
    }

    @Bean
    EventProcessingContextResolverInterface eventProcessingContextResolver() {

        return new EventProcessingContextResolver();
    }

    // HTTP idempotency (ADR 0002)

    @Bean
    IdempotencyRepositoryInterface idempotencyRepository(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            IdempotencyProperties properties) {

        return new IdempotencyRepositoryAdapter(
                jdbcTemplate,
                objectMapper,
                properties.lockTimeout());
    }

    @Bean
    RequestFingerprintGeneratorInterface requestFingerprintGenerator() {

        return new RequestFingerprintGenerator();
    }

    @Bean
    IdempotencyExecutorInterface idempotencyExecutor(
            IdempotencyRepositoryInterface idempotencyRepository,
            RequestFingerprintGeneratorInterface requestFingerprintGenerator,
            JsonSerializerInterface jsonSerializer,
            PlatformTransactionManager transactionManager,
            Clock clock,
            IdempotencyProperties properties) {

        return new IdempotencyExecutor(
                idempotencyRepository,
                requestFingerprintGenerator,
                jsonSerializer,
                transactionManager,
                clock,
                properties.retention(),
                properties.retry().maxAttempts(),
                properties.retry().backoff());
    }

    @Bean
    IdempotencyCleanupService idempotencyCleanupService(
            IdempotencyRepositoryInterface idempotencyRepository,
            PlatformTransactionManager transactionManager,
            Clock clock,
            IdempotencyProperties properties) {

        return new IdempotencyCleanupService(
                idempotencyRepository,
                transactionManager,
                clock,
                properties.cleanup().batchSize());
    }

    @Bean
    @ConditionalOnProperty(prefix = "northgate.platform.idempotency.cleanup", name = "enabled", havingValue = "true", matchIfMissing = true)
    IdempotencyCleanupScheduler idempotencyCleanupScheduler(
            IdempotencyCleanupService idempotencyCleanupService,
            IdempotencyProperties properties) {

        return new IdempotencyCleanupScheduler(
                idempotencyCleanupService,
                properties.cleanup().interval());
    }

    @Bean
    OutboxPublicationRepositoryInterface outboxPublicationRepository(
            OutboxJpaRepository repository,
            Clock clock) {
        return new OutboxPublicationRepositoryAdapter(
                repository,
                clock);
    }
}
