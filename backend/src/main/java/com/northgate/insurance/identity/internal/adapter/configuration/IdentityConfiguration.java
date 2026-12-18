package com.northgate.insurance.identity.internal.adapter.configuration;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.internal.adapter.configuration.providers.AuthenticationPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.configuration.providers.PasswordPolicyProvider;
import com.northgate.insurance.identity.internal.adapter.in.bootstrap.AdministratorBootstrapRunner;
import com.northgate.insurance.identity.internal.adapter.in.security.CurrentActorProvider;
import com.northgate.insurance.identity.internal.adapter.out.persistence.AuthenticationSessionRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.RefreshTokenHashRegistryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.RefreshTokenHistoryRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.UserSecurityLockAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.AuthenticationSessionMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.RefreshTokenHistoryMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.mappers.UserCredentialsMapper;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.AdministratorProtectionRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.AuthenticationSessionJpaRepository;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.RefreshTokenHistoryJpaRepository;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserCredentialsJpaRepository;
import com.northgate.insurance.identity.internal.adapter.out.persistence.repositories.UserCredentialsRepositoryAdapter;
import com.northgate.insurance.identity.internal.adapter.out.security.JwtAccessTokenGenerator;
import com.northgate.insurance.identity.internal.adapter.out.security.PasswordEncoderAdapter;
import com.northgate.insurance.identity.internal.adapter.out.security.RefreshTokenGenerator;
import com.northgate.insurance.identity.internal.adapter.out.security.RefreshTokenHasher;
import com.northgate.insurance.identity.internal.adapter.out.security.RsaKeyProvider;
import com.northgate.insurance.identity.internal.application.commands.activateuser.ActivateUserCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.assignrole.AssignRoleCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.authenticate.AuthenticationCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.authenticate.SessionCreationService;
import com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator.BootstrapAdministratorCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.changepassword.ChangePasswordCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword.IssueTemporaryPasswordCommandHandler;
import com.northgate.insurance.identity.internal.adapter.in.web.security.ServiceKeyVerifier;
import com.northgate.insurance.identity.internal.application.commands.createcredentials.CreateCredentialsCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.createuser.CreateUserCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.deactivateuser.DeactivateUserCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.logout.LogoutCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.refreshtoken.RefreshTokenCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.revokerole.RevokeRoleCommandHandler;
import com.northgate.insurance.identity.internal.application.commands.unlockcredentials.UnlockCredentialsCommandHandler;
import com.northgate.insurance.identity.internal.application.mappers.IdentityAuditEventMapper;
import com.northgate.insurance.identity.internal.application.mappers.IdentityIntegrationEventMapper;
import com.northgate.insurance.identity.internal.application.ports.AccessTokenGeneratorInterface;
import com.northgate.insurance.identity.internal.application.ports.AdministratorProtectionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.AuthenticationSessionRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordEncoderInterface;
import com.northgate.insurance.identity.internal.application.ports.PasswordPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenGeneratorInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHashRegistryInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHasherInterface;
import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHistoryRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.SessionPolicyProviderInterface;
import com.northgate.insurance.identity.internal.application.ports.UserCredentialsRepositoryInterface;
import com.northgate.insurance.identity.internal.application.ports.UserSecurityLockInterface;
import com.northgate.insurance.identity.internal.application.queries.getcurrentuser.GetCurrentUserQueryHandler;
import com.northgate.insurance.identity.internal.application.services.AdministratorProtectionService;
import com.northgate.insurance.identity.internal.application.services.AuthorizationService;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenGenerationService;
import com.northgate.insurance.identity.internal.application.services.RefreshTokenSessionResolver;
import com.northgate.insurance.identity.internal.application.services.SessionRevocationService;
import com.northgate.insurance.identity.internal.application.services.SessionValidationService;
import com.northgate.insurance.identity.internal.domain.valueobjects.SessionPolicy;
import com.northgate.insurance.shared.events.EventProcessorInterface;
import com.northgate.insurance.user.api.interfaces.UserServiceInterface;
import com.northgate.insurance.user.security.UserProvisioningInterface;
import com.northgate.insurance.user.security.UserStatusManagementInterface;

import jakarta.persistence.EntityManager;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
                IdentityProperties.class,
                AdministratorBootstrapProperties.class,
                PasswordResetProperties.class,
                UserCreationProperties.class
})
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
        CreateUserCommandHandler createUserCommandHandler(
                        AuthorizationServiceInterface authorizationService,
                        UserProvisioningInterface userProvisioning,
                        UserSecurityLockInterface userSecurityLock,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordEncoderInterface passwordEncoder,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        UserCreationProperties properties,
                        Clock clock) {

                return new CreateUserCommandHandler(
                                authorizationService,
                                userProvisioning,
                                userSecurityLock,
                                credentialsRepository,
                                passwordEncoder,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                properties.initialPasswordTtl(),
                                clock);
        }

        @Bean
        AssignRoleCommandHandler assignRoleCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        UserSecurityLockInterface userSecurityLock,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new AssignRoleCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                userSecurityLock,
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
                        UserSecurityLockInterface userSecurityLock,
                        AdministratorProtectionService administratorProtectionService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new RevokeRoleCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                userSecurityLock,
                                administratorProtectionService,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        public ChangePasswordCommandHandler changePasswordCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface repository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        Clock clock) {

                return new ChangePasswordCommandHandler(
                                userService,
                                repository,
                                passwordEncoder,
                                passwordPolicyProvider,
                                userSecurityLock,
                                sessionRevocationService,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                sessionRepository,
                                clock);
        }

        @Bean
        IssueTemporaryPasswordCommandHandler issueTemporaryPasswordCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface repository,
                        PasswordEncoderInterface passwordEncoder,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        UserSecurityLockInterface userSecurityLock,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        PasswordResetProperties properties,
                        Clock clock) {

                return new IssueTemporaryPasswordCommandHandler(
                                userService,
                                repository,
                                passwordEncoder,
                                passwordPolicyProvider,
                                userSecurityLock,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                properties.temporaryPasswordTtl(),
                                properties.reissueInterval(),
                                clock);
        }

        @Bean
        ServiceKeyVerifier serviceKeyVerifier(PasswordResetProperties properties) {

                return new ServiceKeyVerifier(properties.serviceKey());
        }

        @Bean
        AuthenticationCommandHandler authenticationCommandHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordEncoderInterface passwordEncoder,
                        AuthenticationPolicyProviderInterface authenticationPolicyProvider,
                        UserSecurityLockInterface userSecurityLock,
                        SessionCreationService sessionCreationService,
                        SessionRevocationService sessionRevocationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        PlatformTransactionManager transactionManager,
                        Clock clock) {

                // Not exposed as a bean, to avoid clashing with the
                // auto-configured TransactionTemplate.
                var readCommittedTransaction = new TransactionTemplate(transactionManager);

                readCommittedTransaction.setPropagationBehavior(
                                TransactionDefinition.PROPAGATION_REQUIRED);

                readCommittedTransaction.setIsolationLevel(
                                TransactionDefinition.ISOLATION_READ_COMMITTED);

                return new AuthenticationCommandHandler(
                                userService,
                                credentialsRepository,
                                passwordEncoder,
                                authenticationPolicyProvider,
                                userSecurityLock,
                                sessionCreationService,
                                sessionRevocationService,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                readCommittedTransaction,
                                clock);
        }

        @Bean
        UnlockCredentialsCommandHandler unlockCredentialsCommandHandler(
                        UserServiceInterface userService,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new UnlockCredentialsCommandHandler(
                                userService,
                                authorizationService,
                                credentialsRepository,
                                userSecurityLock,
                                sessionRevocationService,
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

        @Bean
        CurrentActorProviderInterface currentActorProvider() {

                return new CurrentActorProvider();
        }

        @Bean
        RsaKeyProvider rsaKeyProvider(
                        IdentityProperties properties,
                        ResourceLoader resourceLoader) {

                var jwt = properties.jwt();

                return new RsaKeyProvider(
                                resourceLoader,
                                jwt.privateKeyLocation(),
                                jwt.publicKeyLocation(),
                                jwt.keyId());
        }

        @Bean
        JwtEncoder jwtEncoder(RsaKeyProvider rsaKeyProvider) {

                var rsaKey = new RSAKey.Builder(
                                rsaKeyProvider.getPublicKey())
                                .privateKey(rsaKeyProvider.getPrivateKey())
                                .keyID(rsaKeyProvider.getKeyId())
                                .keyUse(KeyUse.SIGNATURE)
                                .algorithm(JWSAlgorithm.RS256)
                                .build();

                var jwkSet = new JWKSet(rsaKey);

                return new NimbusJwtEncoder(
                                new ImmutableJWKSet<>(jwkSet));
        }

        @Bean
        AccessTokenGeneratorInterface accessTokenGenerator(
                        JwtEncoder jwtEncoder,
                        Clock clock,
                        IdentityProperties properties) {

                var jwt = properties.jwt();

                return new JwtAccessTokenGenerator(
                                jwtEncoder,
                                clock,
                                jwt.issuer(),
                                jwt.audience(),
                                jwt.keyId(),
                                jwt.accessTokenTtl());
        }

        @Bean
        SessionPolicyProviderInterface sessionPolicyProvider(
                        IdentityProperties properties) {

                var session = properties.session();

                var policy = new SessionPolicy(
                                session.refreshTokenTtl(),
                                session.absoluteSessionTtl());

                return () -> policy;
        }

        @Bean
        RefreshTokenGeneratorInterface refreshTokenGenerator(
                        IdentityProperties properties) {

                return new RefreshTokenGenerator(
                                properties.session().refreshTokenSize());
        }

        @Bean
        RefreshTokenHasherInterface refreshTokenHasher() {

                return new RefreshTokenHasher();
        }

        @Bean
        AuthenticationSessionMapper authenticationSessionMapper() {

                return new AuthenticationSessionMapper();
        }

        @Bean
        RefreshTokenHistoryMapper refreshTokenHistoryMapper() {

                return new RefreshTokenHistoryMapper();
        }

        @Bean
        AuthenticationSessionRepositoryInterface authenticationSessionRepository(
                        AuthenticationSessionJpaRepository repository,
                        AuthenticationSessionMapper mapper,
                        EntityManager entityManager) {

                return new AuthenticationSessionRepositoryAdapter(
                                repository,
                                mapper,
                                entityManager);
        }

        @Bean
        RefreshTokenHistoryRepositoryInterface refreshTokenHistoryRepository(
                        RefreshTokenHistoryJpaRepository repository,
                        RefreshTokenHistoryMapper mapper,
                        EntityManager entityManager) {

                return new RefreshTokenHistoryRepositoryAdapter(
                                repository,
                                mapper,
                                entityManager);
        }

        @Bean
        UserSecurityLockInterface userSecurityLock(
                        JdbcTemplate jdbcTemplate,
                        IdentityProperties properties) {

                return new UserSecurityLockAdapter(
                                jdbcTemplate,
                                properties.locking().userLockTimeout());
        }

        @Bean
        DeactivateUserCommandHandler deactivateUserCommandHandler(
                        UserServiceInterface userService,
                        UserStatusManagementInterface userStatusManagement,
                        AuthorizationServiceInterface authorizationService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        AdministratorProtectionService administratorProtectionService,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        Clock clock) {

                return new DeactivateUserCommandHandler(
                                userService,
                                userStatusManagement,
                                authorizationService,
                                credentialsRepository,
                                administratorProtectionService,
                                userSecurityLock,
                                sessionRevocationService,
                                clock);
        }

        @Bean
        ActivateUserCommandHandler activateUserCommandHandler(
                        UserStatusManagementInterface userStatusManagement,
                        AuthorizationServiceInterface authorizationService,
                        UserSecurityLockInterface userSecurityLock,
                        SessionRevocationService sessionRevocationService,
                        Clock clock) {

                return new ActivateUserCommandHandler(
                                userStatusManagement,
                                authorizationService,
                                userSecurityLock,
                                sessionRevocationService,
                                clock);
        }

        @Bean
        RefreshTokenHashRegistryInterface refreshTokenHashRegistry(
                        JdbcTemplate jdbcTemplate) {

                return new RefreshTokenHashRegistryAdapter(jdbcTemplate);
        }

        @Bean
        RefreshTokenGenerationService refreshTokenGenerationService(
                        RefreshTokenGeneratorInterface refreshTokenGenerator,
                        RefreshTokenHasherInterface refreshTokenHasher,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        RefreshTokenHistoryRepositoryInterface historyRepository,
                        RefreshTokenHashRegistryInterface hashRegistry) {

                return new RefreshTokenGenerationService(
                                refreshTokenGenerator,
                                refreshTokenHasher,
                                sessionRepository,
                                historyRepository,
                                hashRegistry);
        }

        @Bean
        SessionCreationService sessionCreationService(
                        UserSecurityLockInterface userSecurityLock,
                        RefreshTokenGenerationService refreshTokenGenerationService,
                        AccessTokenGeneratorInterface accessTokenGenerator,
                        SessionPolicyProviderInterface sessionPolicyProvider,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper) {

                return new SessionCreationService(
                                userSecurityLock,
                                refreshTokenGenerationService,
                                accessTokenGenerator,
                                sessionPolicyProvider,
                                sessionRepository,
                                eventProcessor,
                                auditMapper,
                                integrationMapper);
        }

        @Bean
        SessionRevocationService sessionRevocationService(
                        UserSecurityLockInterface userSecurityLock,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        AuthorizationServiceInterface authorizationService,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new SessionRevocationService(
                                userSecurityLock,
                                sessionRepository,
                                authorizationService,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        SessionValidationService sessionValidationService(
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        Clock clock) {

                return new SessionValidationService(
                                sessionRepository,
                                userService,
                                credentialsRepository,
                                clock);
        }

        @Bean
        RefreshTokenSessionResolver refreshTokenSessionResolver(
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        RefreshTokenHistoryRepositoryInterface historyRepository) {

                return new RefreshTokenSessionResolver(
                                sessionRepository,
                                historyRepository);
        }

        @Bean
        RefreshTokenCommandHandler refreshTokenCommandHandler(
                        RefreshTokenHasherInterface tokenHasher,
                        RefreshTokenSessionResolver sessionResolver,
                        UserSecurityLockInterface userSecurityLock,
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        RefreshTokenHistoryRepositoryInterface historyRepository,
                        Clock clock,
                        RefreshTokenGenerationService refreshTokenGenerationService,
                        SessionPolicyProviderInterface sessionPolicyProvider,
                        AccessTokenGeneratorInterface accessTokenGenerator,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditEventMapper,
                        IdentityIntegrationEventMapper integrationEventMapper) {

                return new RefreshTokenCommandHandler(
                                tokenHasher,
                                sessionResolver,
                                userSecurityLock,
                                userService,
                                credentialsRepository,
                                sessionRepository,
                                historyRepository,
                                clock,
                                refreshTokenGenerationService,
                                sessionPolicyProvider,
                                accessTokenGenerator,
                                eventProcessor,
                                auditEventMapper,
                                integrationEventMapper);
        }

        @Bean
        LogoutCommandHandler logoutCommandHandler(
                        RefreshTokenHasherInterface tokenHasher,
                        RefreshTokenSessionResolver sessionResolver,
                        UserSecurityLockInterface userSecurityLock,
                        AuthenticationSessionRepositoryInterface sessionRepository,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditEventMapper,
                        IdentityIntegrationEventMapper integrationEventMapper,
                        Clock clock) {

                return new LogoutCommandHandler(
                                tokenHasher,
                                sessionResolver,
                                userSecurityLock,
                                sessionRepository,
                                eventProcessor,
                                auditEventMapper,
                                integrationEventMapper,
                                clock);
        }

        @Bean
        GetCurrentUserQueryHandler getCurrentUserQueryHandler(
                        UserServiceInterface userService,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        AuthorizationServiceInterface authorizationService,
                        Clock clock) {

                return new GetCurrentUserQueryHandler(
                                userService,
                                credentialsRepository,
                                authorizationService,
                                clock);
        }

        @Bean
        BootstrapAdministratorCommandHandler bootstrapAdministratorCommandHandler(
                        AdministratorProtectionService administratorProtectionService,
                        UserProvisioningInterface userProvisioning,
                        UserSecurityLockInterface userSecurityLock,
                        UserCredentialsRepositoryInterface credentialsRepository,
                        PasswordPolicyProviderInterface passwordPolicyProvider,
                        PasswordEncoderInterface passwordEncoder,
                        EventProcessorInterface eventProcessor,
                        IdentityAuditEventMapper auditMapper,
                        IdentityIntegrationEventMapper integrationMapper,
                        Clock clock) {

                return new BootstrapAdministratorCommandHandler(
                                administratorProtectionService,
                                userProvisioning,
                                userSecurityLock,
                                credentialsRepository,
                                passwordPolicyProvider,
                                passwordEncoder,
                                eventProcessor,
                                auditMapper,
                                integrationMapper,
                                clock);
        }

        @Bean
        AdministratorBootstrapRunner administratorBootstrapRunner(
                        AdministratorBootstrapProperties properties,
                        BootstrapAdministratorCommandHandler handler) {

                return new AdministratorBootstrapRunner(properties, handler);
        }
}
