package com.northgate.simple;

import com.northgate.simple.identity.common.entity.User;
import com.northgate.simple.identity.common.entity.UserCredentials;
import com.northgate.simple.identity.common.repository.UserCredentialsRepository;
import com.northgate.simple.identity.common.repository.UserRepository;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL container and one Spring context for every integration test. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class PostgresTestBase {

    static final String ADMIN_PASSWORD = "admin-test-password";
    static final String SERVICE_KEY = "test-service-key-" + java.util.UUID.randomUUID();

    @org.springframework.beans.factory.annotation.Autowired
    com.northgate.simple.identity.common.repository.UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Autowired
    com.northgate.simple.identity.common.repository.UserCredentialsRepository credentialsRepository;

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    /** The administrator the main backend would have bootstrapped. */
    @org.junit.jupiter.api.BeforeEach
    void ensureAdministrator() {
        if (userRepository.findByLogin("admin").isPresent()) {
            return;
        }
        var now = java.time.Instant.now();
        var admin = userRepository.save(new com.northgate.simple.identity.common.entity.User(
                java.util.UUID.randomUUID(), "admin", null, "Northgate", "Admin", null, "ADMIN-1", now));
        var credentials = new com.northgate.simple.identity.common.entity.UserCredentials(admin.id(),
                passwordEncoder.encode("unused"), null, null, java.util.Set.of("ADMIN", "AGENT", "RISK_ANALYST"), now);
        credentials.changePassword(passwordEncoder.encode(ADMIN_PASSWORD), now);
        credentialsRepository.save(credentials);
    }

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/testschema");
        // The container has no main backend schema (only its user tables, created for the tests).
        registry.add("simple.policy-number-sequence", () -> "simple.policy_number_seq");
        registry.add("simple.service-key", () -> SERVICE_KEY);
        registry.add("simple.jwt.secret", () -> "test-jwt-secret-" + java.util.UUID.randomUUID());
        registry.add("simple.cookie.secure", () -> "false");
    }
}
