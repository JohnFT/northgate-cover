package com.northgate.simple.task.user;

import java.time.Clock;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.northgate.simple.bean.entity.User;
import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.repository.UserRepository;

/** On an empty users table, creates the administrator from SIMPLE_ADMIN_PASSWORD (if set). */
@Component
public class BootstrapAdminTask implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(BootstrapAdminTask.class);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final SimpleProperties properties;
    private final Clock clock;

    public BootstrapAdminTask(UserRepository users, PasswordEncoder passwords, SimpleProperties properties,
            Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        var admin = properties.admin();
        if (users.count() > 0 || admin.password() == null || admin.password().isBlank()) {
            return;
        }
        users.insert(new User(UUID.randomUUID(), admin.username(), null, "Northgate", "Admin",
                passwords.encode(admin.password()), "ADMIN,AGENT,UNDERWRITER", true, false, clock.instant()));
        LOG.info("Created administrator '{}'", admin.username());
    }
}
