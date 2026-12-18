package com.northgate.insurance.identity.internal.adapter.in.bootstrap;

import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import com.northgate.insurance.identity.internal.adapter.configuration.AdministratorBootstrapProperties;
import com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator.BootstrapAdministratorCommand;
import com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator.BootstrapAdministratorCommandHandler;
import com.northgate.insurance.shared.events.EventProcessingContext;

/**
 * Provisions the initial administrator at startup when
 * {@code northgate.identity.bootstrap.enabled} is true (it is false by
 * default). Runs after Flyway and context refresh; any failure stops startup.
 *
 * <p>
 * Logs never contain the configured username, identification number or
 * password.
 */
public class AdministratorBootstrapRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdministratorBootstrapRunner.class);

    private static final String REASON = "Initial administrator bootstrap";

    private final AdministratorBootstrapProperties properties;
    private final BootstrapAdministratorCommandHandler handler;

    public AdministratorBootstrapRunner(
            AdministratorBootstrapProperties properties,
            BootstrapAdministratorCommandHandler handler) {

        this.properties = Objects.requireNonNull(properties);
        this.handler = Objects.requireNonNull(handler);
    }

    @Override
    public void run(ApplicationArguments args) {

        if (!properties.enabled()) {
            return;
        }

        var correlationId = UUID.randomUUID();

        var result = handler.handle(
                new BootstrapAdministratorCommand(
                        properties.username(),
                        properties.email(),
                        properties.password(),
                        properties.firstName(),
                        properties.lastName(),
                        properties.idNumber(),
                        REASON),
                new EventProcessingContext(correlationId, correlationId));

        result.ifPresentOrElse(
                userId -> LOGGER.warn(
                        "Initial administrator provisioned (userId={}). Disable administrator "
                                + "bootstrap and remove the ADMIN_BOOTSTRAP_* secrets.",
                        userId.value()),
                () -> LOGGER.info(
                        "Administrator bootstrap skipped: an active administrator exists. "
                                + "Bootstrap can be disabled."));
    }
}
