package com.northgate.insurance.support;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * Throwaway infrastructure for Spring application context tests: one
 * PostgreSQL 17 and one RabbitMQ 4.2 container per test JVM, plus a random JWT
 * signing secret.
 *
 * <p>
 * Every connection property of the application is overridden, so a context
 * test can never reach the developer's database, broker or JWT secret, whatever
 * DB_URL, RABBITMQ_* or JWT_* environment variables are set. Docker is
 * mandatory: without it these tests fail instead of being skipped.
 */
public final class IsolatedInfrastructure {

    /** HS256 access-token secret; random per JVM. */
    private static final String JWT_SECRET = randomSecret();

    /** Shared secret of the BFF for POST /api/auth/temporary-password; random per JVM. */
    public static final String SERVICE_KEY = "test-service-key-" + java.util.UUID.randomUUID();

    public static final String POSTGRES_IMAGE = "postgres:17-alpine";

    public static final String RABBITMQ_IMAGE = "rabbitmq:4.2-management";

    private static PostgreSQLContainer postgres;

    private static RabbitMQContainer rabbitmq;

    private IsolatedInfrastructure() {
    }

    public static synchronized PostgreSQLContainer postgres() {
        if (postgres == null) {
            postgres = new PostgreSQLContainer(POSTGRES_IMAGE)
                    .withDatabaseName("northgate_it")
                    .withUsername("northgate_it")
                    .withPassword("northgate_it");
            postgres.start();
            Runtime.getRuntime().addShutdownHook(new Thread(postgres::stop));
        }
        return postgres;
    }

    public static synchronized RabbitMQContainer rabbitmq() {
        if (rabbitmq == null) {
            rabbitmq = new RabbitMQContainer(RABBITMQ_IMAGE);
            rabbitmq.start();
            Runtime.getRuntime().addShutdownHook(new Thread(rabbitmq::stop));
        }
        return rabbitmq;
    }

    /** Registers isolated connection settings for the whole application. */
    public static void register(DynamicPropertyRegistry registry) {
        register(registry, "northgate_it");
    }

    /**
     * Registers isolated settings using {@code databaseName}, a database of
     * the shared container created on first use. Contexts with different
     * messaging settings use different databases so they never observe each
     * other's outbox rows or read models.
     */
    public static void register(DynamicPropertyRegistry registry, String databaseName) {

        PostgreSQLContainer database = postgres();
        RabbitMQContainer broker = rabbitmq();
        String jdbcUrl = database(databaseName);

        registry.add("spring.datasource.url", () -> jdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "20");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");

        registry.add("spring.rabbitmq.host", broker::getHost);
        registry.add("spring.rabbitmq.port", broker::getAmqpPort);
        registry.add("spring.rabbitmq.username", broker::getAdminUsername);
        registry.add("spring.rabbitmq.password", broker::getAdminPassword);
        registry.add("spring.rabbitmq.virtual-host", () -> "/");
        registry.add("spring.rabbitmq.ssl.enabled", () -> "false");

        registry.add("northgate.identity.jwt.secret", () -> JWT_SECRET);
        registry.add("northgate.identity.bootstrap.enabled", () -> "false");
        registry.add("northgate.identity.password-reset.service-key", () -> SERVICE_KEY);
    }

    private static synchronized String database(String name) {

        if (!name.matches("[a-z_]{1,40}")) {
            throw new IllegalArgumentException("Invalid test database name");
        }

        PostgreSQLContainer container = postgres();

        if (!name.equals(container.getDatabaseName())) {
            try (var connection = java.sql.DriverManager.getConnection(
                    container.getJdbcUrl(), container.getUsername(), container.getPassword());
                    var statement = connection.createStatement();
                    var exists = statement.executeQuery(
                            "SELECT 1 FROM pg_database WHERE datname = '" + name + "'")) {

                if (!exists.next()) {
                    statement.execute("CREATE DATABASE " + name);
                }
            } catch (java.sql.SQLException exception) {
                throw new IllegalStateException("Cannot create test database " + name, exception);
            }
        }

        return container.getJdbcUrl().replace("/" + container.getDatabaseName(), "/" + name);
    }

    private static String randomSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
