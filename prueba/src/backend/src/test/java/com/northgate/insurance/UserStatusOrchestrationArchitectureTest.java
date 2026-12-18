package com.northgate.insurance;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.time.Instant;
import java.util.Set;

import com.northgate.insurance.identity.internal.domain.aggregates.UserCredentials;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.internal.domain.aggregates.User;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * User status changes must go through the Identity orchestration, which holds
 * the user security lock, enforces administrator protection and revokes
 * sessions in the same transaction.
 *
 * <p>
 * System provisioning (users and credentials with no human actor) is reachable
 * only from the administrator bootstrap.
 */
@AnalyzeClasses(
        packages = "com.northgate.insurance",
        importOptions = ImportOption.DoNotIncludeTests.class)
public class UserStatusOrchestrationArchitectureTest {

    @ArchTest
    static final ArchRule onlyIdentityOrchestrationUsesUserStatusManagement = noClasses()
            .that()
            .resideOutsideOfPackages(
                    "com.northgate.insurance.user..",
                    "com.northgate.insurance.identity.internal.application.commands.deactivateuser..",
                    "com.northgate.insurance.identity.internal.application.commands.activateuser..",
                    "com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator..",
                    "com.northgate.insurance.identity.internal.application.commands.createuser..",
                    "com.northgate.insurance.identity.internal.adapter.configuration..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.northgate.insurance.user.security..");

    @ArchTest
    static final ArchRule userStatusChangesOnlyThroughStatusManagement = noClasses()
            .that()
            .doNotHaveSimpleName("UserStatusManagementService")
            .should()
            .callMethod(User.class, "deactivate", UserId.class, String.class, Instant.class)
            .orShould()
            .callMethod(User.class, "activate", UserId.class, String.class, Instant.class);

    @ArchTest
    static final ArchRule systemUserCreationOnlyThroughProvisioning = noClasses()
            .that()
            .doNotHaveSimpleName("UserProvisioningService")
            .and()
            .doNotHaveSimpleName("User")
            .should()
            .callMethod(User.class, "createBySystem",
                    String.class, String.class, String.class, String.class, String.class, Instant.class);

    @ArchTest
    static final ArchRule systemCredentialsOnlyThroughBootstrap = noClasses()
            .that()
            .doNotHaveSimpleName("BootstrapAdministratorCommandHandler")
            .and()
            .doNotHaveSimpleName("UserCredentials")
            .should()
            .callMethod(UserCredentials.class, "createBySystem",
                    UserId.class, PasswordHash.class, Set.class, String.class, Instant.class);
}
