package com.northgate.insurance.user.internal.adapter.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.security.UserProvisioningInterface;
import com.northgate.insurance.user.security.UserStatusManagementInterface;
import com.northgate.insurance.user.internal.adapter.out.persistence.mappers.UserMapper;
import com.northgate.insurance.user.internal.adapter.out.persistence.repositories.UserJpaRepository;
import com.northgate.insurance.user.internal.adapter.out.persistence.repositories.UserRepositoryAdapter;
import com.northgate.insurance.user.internal.application.mappers.UserAuditEventMapper;
import com.northgate.insurance.user.internal.application.mappers.UserIntegrationEventMapper;
import com.northgate.insurance.user.internal.application.ports.UserRepositoryInterface;
import com.northgate.insurance.user.internal.application.services.UserService;
import com.northgate.insurance.user.internal.application.services.UserProvisioningService;
import com.northgate.insurance.user.internal.application.services.UserStatusManagementService;

@Configuration(proxyBeanMethods = false)
public class UserConfiguration {

    @Bean
    UserMapper userMapper() {
        return new UserMapper();
    }

    @Bean
    UserRepositoryInterface userRepository(
            UserJpaRepository repository,
            UserMapper mapper) {

        return new UserRepositoryAdapter(
                repository,
                mapper);
    }

    @Bean
    UserServiceInterface userService(
            UserRepositoryInterface repository) {

        return new UserService(repository);
    }

    @Bean
    UserAuditEventMapper userAuditEventMapper() {
        return new UserAuditEventMapper();
    }

    @Bean
    UserIntegrationEventMapper userIntegrationEventMapper() {

        return new UserIntegrationEventMapper();
    }

    @Bean
    UserStatusManagementInterface userStatusManagement(
            UserRepositoryInterface repository,
            EventProcessorInterface eventProcessor,
            UserAuditEventMapper auditMapper,
            UserIntegrationEventMapper integrationMapper) {

        return new UserStatusManagementService(
                repository,
                eventProcessor,
                auditMapper,
                integrationMapper);
    }

    @Bean
    UserProvisioningInterface userProvisioning(
            UserRepositoryInterface repository,
            EventProcessorInterface eventProcessor,
            UserAuditEventMapper auditMapper,
            UserIntegrationEventMapper integrationMapper) {

        return new UserProvisioningService(
                repository,
                eventProcessor,
                auditMapper,
                integrationMapper);
    }
}
