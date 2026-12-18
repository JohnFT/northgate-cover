package com.northgate.insurance.projection.internal.adapter.configuration;

import java.time.Clock;
import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import com.northgate.insurance.projection.api.ProjectionAdministrationInterface;
import com.northgate.insurance.projection.internal.adapter.out.persistence.PolicyReadModelRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ProcessedEventRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ProjectionCheckpointRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.QuoteReadModelRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ReadModelMaintenanceAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.StagedEventRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.serialization.JacksonIntegrationEventPayloadReader;
import com.northgate.insurance.projection.internal.application.ordering.DeclaredCountCompletenessPolicy;
import com.northgate.insurance.projection.internal.application.ports.IntegrationEventPayloadReaderInterface;
import com.northgate.insurance.projection.internal.application.ports.ProcessedEventRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.ProjectionCheckpointRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;
import com.northgate.insurance.projection.internal.application.ports.ReadModelMaintenanceInterface;
import com.northgate.insurance.projection.internal.application.ports.StagedEventRepositoryInterface;
import com.northgate.insurance.projection.internal.application.projectors.PolicyReadModelProjector;
import com.northgate.insurance.projection.internal.application.projectors.QuoteSummaryProjector;
import com.northgate.insurance.projection.internal.application.services.PolicyReadModelQueryService;
import com.northgate.insurance.projection.internal.application.services.ProjectionAdministrationService;
import com.northgate.insurance.projection.internal.application.services.ProjectionEventProcessor;
import com.northgate.insurance.projection.internal.application.services.QuoteReadModelQueryService;

/**
 * Wiring of the projection module. The RabbitMQ transport that calls
 * {@link ProjectionEventProcessorInterface} is configured separately and
 * conditionally in {@code ProjectionMessagingConfiguration} (ADR 0004).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProjectionProperties.class)
class ProjectionConfiguration {

    @Bean
    ProcessedEventRepositoryInterface projectionProcessedEventRepository(JdbcTemplate jdbcTemplate) {
        return new ProcessedEventRepositoryAdapter(jdbcTemplate);
    }

    @Bean
    ProjectionCheckpointRepositoryInterface projectionCheckpointRepository(
            JdbcTemplate jdbcTemplate,
            ProjectionProperties properties) {

        return new ProjectionCheckpointRepositoryAdapter(jdbcTemplate, properties.checkpointLockTimeout());
    }

    @Bean
    StagedEventRepositoryInterface projectionStagedEventRepository(JdbcTemplate jdbcTemplate) {
        return new StagedEventRepositoryAdapter(jdbcTemplate);
    }

    @Bean
    QuoteReadModelRepositoryAdapter quoteReadModelRepository(JdbcTemplate jdbcTemplate) {
        return new QuoteReadModelRepositoryAdapter(jdbcTemplate);
    }

    @Bean
    PolicyReadModelRepositoryAdapter policyReadModelRepository(JdbcTemplate jdbcTemplate) {
        return new PolicyReadModelRepositoryAdapter(jdbcTemplate);
    }

    @Bean
    ReadModelMaintenanceInterface readModelMaintenance(JdbcTemplate jdbcTemplate) {
        return new ReadModelMaintenanceAdapter(jdbcTemplate);
    }

    @Bean
    IntegrationEventPayloadReaderInterface projectionPayloadReader() {
        return new JacksonIntegrationEventPayloadReader();
    }

    @Bean
    ProjectionEventProcessorInterface projectionEventProcessor(
            ProcessedEventRepositoryInterface processedEvents,
            ProjectionCheckpointRepositoryInterface checkpoints,
            StagedEventRepositoryInterface stagedEvents,
            QuoteReadModelRepositoryAdapter quoteRepository,
            PolicyReadModelRepositoryAdapter policyRepository,
            IntegrationEventPayloadReaderInterface payloadReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {

        return new ProjectionEventProcessor(
                processedEvents,
                checkpoints,
                stagedEvents,
                List.of(
                        DeclaredCountCompletenessPolicy.forQuotes(),
                        DeclaredCountCompletenessPolicy.forPolicies()),
                List.of(
                        new QuoteSummaryProjector(quoteRepository, payloadReader),
                        new PolicyReadModelProjector(policyRepository, payloadReader)),
                transactionManager,
                clock);
    }

    @Bean
    ProjectionAdministrationInterface projectionAdministration(
            ProjectionEventProcessorInterface processor,
            StagedEventRepositoryInterface stagedEvents,
            ProjectionCheckpointRepositoryInterface checkpoints,
            ReadModelMaintenanceInterface maintenance,
            Clock clock,
            ProjectionProperties properties) {

        return new ProjectionAdministrationService(
                processor,
                stagedEvents,
                checkpoints,
                maintenance,
                clock,
                properties.stalledThreshold());
    }

    @Bean
    QuoteReadModelQueryService quoteReadModelQueryService(
            QuoteReadModelRepositoryAdapter quoteRepository,
            Clock clock) {

        return new QuoteReadModelQueryService(quoteRepository, clock);
    }

    @Bean
    PolicyReadModelQueryService policyReadModelQueryService(
            PolicyReadModelRepositoryAdapter policyRepository,
            Clock clock) {

        return new PolicyReadModelQueryService(policyRepository, clock);
    }
}
