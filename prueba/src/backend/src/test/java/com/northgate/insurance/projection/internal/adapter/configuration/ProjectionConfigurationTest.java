package com.northgate.insurance.projection.internal.adapter.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.northgate.insurance.projection.internal.application.models.ProjectionConsumer;
import com.northgate.insurance.projection.internal.application.models.ProjectionOutcome;
import com.northgate.insurance.projection.internal.application.ports.ProjectionEventProcessorInterface;
import com.northgate.insurance.projection.internal.application.ports.ReadModelMaintenanceInterface;
import com.northgate.insurance.projection.internal.application.services.PolicyReadModelQueryService;
import com.northgate.insurance.projection.internal.application.services.QuoteReadModelQueryService;
import com.northgate.insurance.projection.support.IntegrationEventFixtures.PolicyStream;
import com.northgate.insurance.projection.support.ReadModelPostgres;

/**
 * Wires {@link ProjectionConfiguration} alone against the isolated
 * PostgreSQL, with the infrastructure beans the application provides
 * (DataSource, JdbcTemplate, transaction manager, Clock). The full
 * application context is not started: it would need the development
 * database and RabbitMQ.
 */
@Testcontainers
class ProjectionConfigurationTest {

    private static final Instant NOW = Instant.parse("2027-01-10T09:00:00Z");

    @Test
    void wiresAWorkingProjectionWithoutAnyMessageListener() {
        ReadModelPostgres db = ReadModelPostgres.get();
        db.reset();

        new ApplicationContextRunner()
                // Non-closeable wrapper: closing the context must not close the shared pool.
                .withBean(DataSource.class, () -> new DelegatingDataSource(db.dataSource()))
                .withBean(JdbcTemplate.class, db::jdbc)
                .withBean(PlatformTransactionManager.class, db::transactionManager)
                .withBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC))
                .withUserConfiguration(ProjectionConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ProjectionEventProcessorInterface.class);
                    assertThat(context).hasSingleBean(ReadModelMaintenanceInterface.class);
                    assertThat(context).hasSingleBean(QuoteReadModelQueryService.class);
                    assertThat(context).hasSingleBean(PolicyReadModelQueryService.class);
                    assertThat(context.getBeanNamesForType(
                            Class.forName("org.springframework.amqp.rabbit.listener.MessageListenerContainer")))
                            .isEmpty();

                    var stream = new PolicyStream(LocalDate.parse("2027-02-01"), "POL-2027-000777");
                    var processor = context.getBean(ProjectionEventProcessorInterface.class);
                    var v1 = stream.issue(NOW, "100000.00", "1200.00");

                    processor.process(ProjectionConsumer.POLICY_READ_MODEL, v1.lifecycle());
                    assertThat(processor.process(ProjectionConsumer.POLICY_READ_MODEL, v1.movements()).outcome())
                            .isEqualTo(ProjectionOutcome.APPLIED);

                    assertThat(context.getBean(PolicyReadModelQueryService.class)
                            .findDetails(stream.policyId(), LocalDate.parse("2027-03-01")))
                            .isPresent();
                });
    }
}
