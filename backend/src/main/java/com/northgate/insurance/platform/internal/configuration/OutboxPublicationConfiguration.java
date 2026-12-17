package com.northgate.insurance.platform.internal.configuration;

import java.time.Clock;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.northgate.insurance.platform.api.interfaces.IntegrationEventHistoryInterface;
import com.northgate.insurance.platform.api.interfaces.OutboxAdministrationInterface;
import com.northgate.insurance.platform.internal.adapters.in.scheduling.OutboxMonitoringScheduler;
import com.northgate.insurance.platform.internal.adapters.in.scheduling.OutboxPublisherScheduler;
import com.northgate.insurance.platform.internal.adapters.out.messaging.RabbitMQIntegrationEventPublisher;
import com.northgate.insurance.platform.internal.adapters.out.metrics.MicrometerOutboxMetrics;
import com.northgate.insurance.platform.internal.adapters.out.persistence.IntegrationEventHistoryAdapter;
import com.northgate.insurance.platform.internal.adapters.out.persistence.repositories.OutboxJpaRepository;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventPublisherInterface;
import com.northgate.insurance.platform.internal.application.ports.IntegrationEventSerializerInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxMetricsInterface;
import com.northgate.insurance.platform.internal.application.ports.OutboxPublicationRepositoryInterface;
import com.northgate.insurance.platform.internal.application.services.messaging.OutboxAdministrationService;
import com.northgate.insurance.platform.internal.application.services.messaging.OutboxMonitoringService;
import com.northgate.insurance.platform.internal.application.services.messaging.OutboxPublisherService;
import com.northgate.insurance.platform.internal.application.services.messaging.RetryBackoffPolicy;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Transactional outbox publication (ADR 0004).
 *
 * <p>
 * The publisher and its scheduler exist only with
 * {@code northgate.platform.messaging.publisher.enabled=true}
 * ({@code OUTBOX_PUBLISHER_ENABLED}). Without it, business commands still
 * commit their outbox rows, which wait as PENDING. Administration (inspection,
 * replay) and monitoring are always available.
 */
@Configuration(proxyBeanMethods = false)
public class OutboxPublicationConfiguration {

    @Bean
    OutboxMetricsInterface outboxMetrics(MeterRegistry meterRegistry, Clock clock) {
        return new MicrometerOutboxMetrics(meterRegistry, clock);
    }

    @Bean
    OutboxAdministrationInterface outboxAdministration(
            OutboxPublicationRepositoryInterface repository,
            AuditRepositoryInterface auditRepository,
            OutboxMetricsInterface metrics,
            PlatformTransactionManager transactionManager,
            Clock clock,
            MessagingProperties properties) {

        return new OutboxAdministrationService(
                repository,
                auditRepository,
                metrics,
                transactionManager,
                clock,
                properties.publisher().enabled());
    }

    @Bean
    IntegrationEventHistoryInterface integrationEventHistory(OutboxJpaRepository repository) {
        return new IntegrationEventHistoryAdapter(repository);
    }

    @Bean
    OutboxMonitoringService outboxMonitoringService(
            OutboxPublicationRepositoryInterface repository,
            OutboxMetricsInterface metrics) {

        return new OutboxMonitoringService(repository, metrics);
    }

    @Bean
    @ConditionalOnProperty(prefix = "northgate.platform.messaging.monitoring", name = "enabled", havingValue = "true", matchIfMissing = true)
    OutboxMonitoringScheduler outboxMonitoringScheduler(
            OutboxMonitoringService monitoringService,
            MessagingProperties properties) {

        return new OutboxMonitoringScheduler(monitoringService, properties.monitoring().interval());
    }

    @Bean
    @ConditionalOnProperty(prefix = "northgate.platform.messaging.publisher", name = "enabled", havingValue = "true")
    IntegrationEventPublisherInterface integrationEventPublisher(
            RabbitTemplate rabbitTemplate,
            IntegrationEventSerializerInterface serializer,
            MessagingProperties properties) {

        return new RabbitMQIntegrationEventPublisher(
                rabbitTemplate,
                serializer,
                properties.exchange(),
                properties.publisher().confirmTimeout());
    }

    @Bean
    @ConditionalOnProperty(prefix = "northgate.platform.messaging.publisher", name = "enabled", havingValue = "true")
    OutboxPublisherService outboxPublisherService(
            OutboxPublicationRepositoryInterface repository,
            IntegrationEventPublisherInterface publisher,
            OutboxMetricsInterface metrics,
            MessagingProperties properties,
            Clock clock) {

        var publisherProperties = properties.publisher();

        return new OutboxPublisherService(
                repository,
                publisher,
                new RetryBackoffPolicy(
                        publisherProperties.initialRetryDelay(),
                        publisherProperties.maxRetryDelay(),
                        () -> ThreadLocalRandom.current().nextDouble()),
                metrics,
                publisherProperties.batchSize(),
                publisherProperties.maxAttempts(),
                publisherProperties.leaseDuration(),
                clock);
    }

    @Bean
    @ConditionalOnProperty(prefix = "northgate.platform.messaging.publisher", name = "enabled", havingValue = "true")
    OutboxPublisherScheduler outboxPublisherScheduler(
            OutboxPublisherService publisherService,
            MessagingProperties properties) {

        return new OutboxPublisherScheduler(publisherService, properties.publisher().pollingInterval());
    }
}
