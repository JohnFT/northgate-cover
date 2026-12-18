package com.northgate.insurance.projection.support;

import java.time.Clock;
import java.util.List;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.northgate.insurance.projection.internal.adapter.out.persistence.PolicyReadModelRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ProcessedEventRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ProjectionCheckpointRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.QuoteReadModelRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.ReadModelMaintenanceAdapter;
import com.northgate.insurance.projection.internal.adapter.out.persistence.StagedEventRepositoryAdapter;
import com.northgate.insurance.projection.internal.adapter.out.serialization.JacksonIntegrationEventPayloadReader;
import com.northgate.insurance.projection.internal.application.ordering.VersionManifestCompletenessPolicy;
import com.northgate.insurance.projection.internal.application.projectors.AggregateVersionProjectorInterface;
import com.northgate.insurance.projection.internal.application.projectors.PolicyReadModelProjector;
import com.northgate.insurance.projection.internal.application.projectors.QuoteSummaryProjector;
import com.northgate.insurance.projection.internal.application.services.ProjectionEventProcessor;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * One throwaway PostgreSQL container per test JVM, migrated with every
 * Flyway migration of the application (V1..V22), so the read model is
 * verified against the real schema. Never connects to a development
 * database.
 */
public final class ReadModelPostgres {

    private static final String IMAGE = "postgres:17-alpine";

    private static ReadModelPostgres instance;

    private final PostgreSQLContainer container;

    private final HikariDataSource dataSource;

    private final JdbcTemplate jdbcTemplate;

    private final DataSourceTransactionManager transactionManager;

    private ReadModelPostgres() {
        container = new PostgreSQLContainer(IMAGE)
                .withDatabaseName("northgate_projection_test")
                .withUsername("projection_test")
                .withPassword("projection_test");
        container.start();

        Flyway.configure()
                .dataSource(container.getJdbcUrl(), container.getUsername(), container.getPassword())
                .locations("classpath:db/migration")
                .defaultSchema("public")
                .load()
                .migrate();

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(container.getJdbcUrl());
        config.setUsername(container.getUsername());
        config.setPassword(container.getPassword());
        config.setMaximumPoolSize(24);
        config.setAutoCommit(true);

        dataSource = new HikariDataSource(config);
        jdbcTemplate = new JdbcTemplate(dataSource);
        transactionManager = new DataSourceTransactionManager(dataSource);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            dataSource.close();
            container.stop();
        }));
    }

    public static synchronized ReadModelPostgres get() {
        if (instance == null) {
            instance = new ReadModelPostgres();
        }
        return instance;
    }

    public DataSource dataSource() {
        return dataSource;
    }

    public JdbcTemplate jdbc() {
        return jdbcTemplate;
    }

    public PlatformTransactionManager transactionManager() {
        return transactionManager;
    }

    public TransactionTemplate readCommitted() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return template;
    }

    public void reset() {
        new ReadModelMaintenanceAdapter(jdbcTemplate).truncateAll();
    }

    public ProcessedEventRepositoryAdapter processedEvents() {
        return new ProcessedEventRepositoryAdapter(jdbcTemplate);
    }

    public ProjectionCheckpointRepositoryAdapter checkpoints() {
        return new ProjectionCheckpointRepositoryAdapter(jdbcTemplate);
    }

    public StagedEventRepositoryAdapter stagedEvents() {
        return new StagedEventRepositoryAdapter(jdbcTemplate);
    }

    public QuoteReadModelRepositoryAdapter quotes() {
        return new QuoteReadModelRepositoryAdapter(jdbcTemplate);
    }

    public PolicyReadModelRepositoryAdapter policies() {
        return new PolicyReadModelRepositoryAdapter(jdbcTemplate);
    }

    public ProjectionEventProcessor processor(Clock clock) {
        var reader = new JacksonIntegrationEventPayloadReader();

        return processor(clock, List.of(
                new QuoteSummaryProjector(quotes(), reader),
                new PolicyReadModelProjector(policies(), reader)));
    }

    public ProjectionEventProcessor processor(Clock clock, List<AggregateVersionProjectorInterface> projectors) {
        return new ProjectionEventProcessor(
                processedEvents(),
                checkpoints(),
                stagedEvents(),
                List.of(
                        VersionManifestCompletenessPolicy.forQuotes(),
                        VersionManifestCompletenessPolicy.forPolicies()),
                projectors,
                transactionManager,
                clock);
    }

    public long count(String table) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM read_model." + table, Long.class);
        return count == null ? 0 : count;
    }
}
