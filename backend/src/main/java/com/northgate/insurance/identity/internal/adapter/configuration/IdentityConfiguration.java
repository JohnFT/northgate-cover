package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.internal.adapter.configuration.providers.AuthenticationPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.configuration.providers.PasswordPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.UserCredentialsMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.AdministratorProtectionRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserCredentialsJpaRepository;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserCredentialsRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.security.PasswordEncoderAdapter;
import com.northgate.insurance.identity.internal.application.commands.assignrole.AssignRoleCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.authenticate.AuthenticationCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.changepassword.ChangePasswordCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.createcredentials.CreateCredentialsCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.revokerole.RevokeRoleCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.unlockcredentials.UnlockCredentialsCommandHandler;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AdministratorProtectionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.application.services.AuthorizationService;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(IdentityProperties.class)
public class IdentityConfiguration {

        @Bean
        public AuthenticationPolicyProviderInterface authenticationPolicyProvider(
                        IdentityProperties properties) {

                return new AuthenticationPolicyProvider(
                                properties.authentication().toDomain());
        }

        @Bean
        public PasswordPolicyProviderInterface passwordPolicyProvider(
                        IdentityProperties properties) {

                return new PasswordPolicyProvider(
                                properties.password().toDomain());
        }

        @Bean
        public PasswordEncoderInterface passwordEncoder(
                        IdentityProperties properties) {
                var hashing = properties.hashing();

                var encoder = new Argon2PasswordEncoder(
                                hashing.saltLength(),
                                hashing.hashLength(),
                                hashing.parallelism(),
                                hashing.memory(),
                                hashing.iterations());

                return new PasswordEncoderAdapter(encoder);
        }

        @Bean
        UserCredentialsMapper userCredentialsMapper() {
                return new UserCredentialsMapper();
        }

        @Bean
        UserCredentialsRepositoryInterface userCredentialsRepository(
                        UserCredentialsJpaRepository repository,
                        UserCredentialsMapper mapper) {

                return new UserCredentialsRepositoryAdapter(
                                repository,
                                mapper);
        }

        @Bean
        AdministratorProtectionRepositoryInterface administratorProtectionRepository(
                        JdbcTemplate jdbcTemplate) {

                return new AdministratorProtectionRepositoryAdapter(
                                jdbcTemplate);
        }

        @Bean
        CreateCredentialsCommandHandler createCredentialsCommandHandler(UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {
                return new CreateCredentialsCommandHandler(userService,
                                authorizationService,
                                credentialsRepository,
                                passwordEncoder,
                                passwordPolicyProvider,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        AssignRoleCommandHandler assignRoleCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new AssignRoleCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        RevokeRoleCommandHandler revokeRoleCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        AdministratorProtectionService administratorProtectionService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new RevokeRoleCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                administratorProtectionService,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        ChangePasswordCommandHandler changePasswordCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new ChangePasswordCommandHandler(
                                userService,
                                credentialsRepository,
                                passwordEncoder,
                                passwordPolicyProvider,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        AuthenticationCommandHandler authenticationCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordEncoderInterface passwordEncoder,
                        AuthenticationPolicyProviderInterface authenticationPolicyProvider,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new AuthenticationCommandHandler(
                                userService,
                                credentialsRepository,
                                passwordEncoder,
                                authenticationPolicyProvider,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        UnlockCredentialsCommandHandler unlockCredentialsCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new UnlockCredentialsCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        AuthorizationServiceInterface authorizationService(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        Clock clock) {
                return new AuthorizationService(
                                userService,
                                credentialsRepository,
                                clock);
        }

        @Bean
        IdentityAuditEventMapper identityAuditEventMapper() {
                return new IdentityAuditEventMapper();
        }

        @Bean
        IdentityIntegrationEventMapper identityIntegrationEventMapper() {
                return new IdentityIntegrationEventMapper();
        }

        @Bean
        AdministratorProtectionService administratorProtectionService(
                        AdministratorProtectionRepositoryInterface repository) {
                return new AdministratorProtectionService(repository);
        }

}