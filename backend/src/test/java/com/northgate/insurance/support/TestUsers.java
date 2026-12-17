package com.northgate.insurance.support;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator.BootstrapAdministratorCommand;
import com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator.BootstrapAdministratorCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.createcredentials.CreateCredentialsCommand;
import com.northgate.insurance.identity.internal.application.commands.createcredentials.CreateCredentialsCommandHandler;
import com.northgate.insurance.shared.events.EventProcessingContext;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.security.UserProvisioningInterface;

/**
 * Creates test users through the real handlers: the first administrator via
 * the bootstrap handler, every other user by that administrator. Usernames
 * and the password are random per test JVM; nothing reusable is committed.
 */
public final class TestUsers {

    /** Random per test JVM; satisfies the 15..128 character password policy. */
    public static final String PASSWORD = "it-" + UUID.randomUUID();

    /** One administrator per test database (keyed by JDBC URL). */
    private static final java.util.Map<String, TestUser> ADMINISTRATORS = new java.util.HashMap<>();

    private TestUsers() {
    }

    public record TestUser(UserId id, String username, String password, Role role, String email) {
    }

    public static synchronized TestUser administrator(ApplicationContext context) {

        String database = context.getEnvironment().getRequiredProperty("spring.datasource.url");
        TestUser administrator = ADMINISTRATORS.get(database);

        if (administrator == null) {
            String username = uniqueUsername(Role.ADMIN);

            UserId id = context.getBean(BootstrapAdministratorCommandHandler.class)
                    .handle(new BootstrapAdministratorCommand(
                            username, emailOf(username), PASSWORD, "Test", "Administrator", "ID-" + username,
                            "Integration test administrator"), newContext())
                    .orElseThrow(() -> new IllegalStateException(
                            "An administrator already exists: the test database is not isolated"));

            administrator = new TestUser(id, username, PASSWORD, Role.ADMIN, emailOf(username));
            ADMINISTRATORS.put(database, administrator);
        }

        return administrator;
    }

    public static synchronized TestUser create(ApplicationContext context, Role role) {

        TestUser admin = administrator(context);

        var transactions = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        String username = uniqueUsername(role);
        var eventContext = newContext();
        var clock = context.getBean(Clock.class);

        UserId id = transactions.execute(status -> context.getBean(UserProvisioningInterface.class)
                .provisionBySystem(username, emailOf(username), "Test", role.name(), "ID-" + username,
                        "Integration test user", clock.instant(), eventContext));

        context.getBean(CreateCredentialsCommandHandler.class).handle(
                new CreateCredentialsCommand(id, PASSWORD, Set.of(role), admin.id(), "Integration test user"),
                eventContext);

        return new TestUser(id, username, PASSWORD, role, emailOf(username));
    }

    /** Mixed case on purpose: emails are stored lower-cased. */
    private static String emailOf(String username) {
        return username + "@Example.TEST";
    }

    private static String uniqueUsername(Role role) {
        return role.name().toLowerCase().replace('_', '-') + "-" + UUID.randomUUID().toString().substring(0, 12);
    }

    private static EventProcessingContext newContext() {
        return new EventProcessingContext(UUID.randomUUID(), UUID.randomUUID());
    }
}
