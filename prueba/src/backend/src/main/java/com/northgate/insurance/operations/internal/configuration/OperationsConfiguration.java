package com.northgate.insurance.operations.internal.configuration;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.northgate.insurance.operations.internal.application.ProjectionRebuildService;
import com.northgate.insurance.platform.api.interfaces.IntegrationEventHistoryInterface;
import com.northgate.insurance.projection.api.ProjectionAdministrationInterface;
import com.northgate.insurance.shared.audit.AuditRepositoryInterface;

@Configuration(proxyBeanMethods = false)
public class OperationsConfiguration {

    @Bean
    ProjectionRebuildService projectionRebuildService(
            IntegrationEventHistoryInterface history,
            ProjectionAdministrationInterface projections,
            AuditRepositoryInterface auditRepository,
            PlatformTransactionManager transactionManager,
            Clock clock) {

        return new ProjectionRebuildService(history, projections, auditRepository, transactionManager, clock);
    }
}
