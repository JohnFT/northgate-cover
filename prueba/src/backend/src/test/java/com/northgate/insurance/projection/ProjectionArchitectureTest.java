package com.northgate.insurance.projection;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Module boundaries of the CQRS projection (ADR 0003). Production classes
 * only; the tests deliberately use producer mappers as contract fixtures.
 */
@AnalyzeClasses(packages = "com.northgate.insurance", importOptions = ImportOption.DoNotIncludeTests.class)
class ProjectionArchitectureTest {

    @ArchTest
    static final ArchRule projectionDependsOnPublicContractsOnly = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.northgate.insurance.quotation..",
                    "com.northgate.insurance.policy..",
                    "com.northgate.insurance.ledger..",
                    "com.northgate.insurance.identity.internal..",
                    "com.northgate.insurance.user.internal..",
                    "com.northgate.insurance.rating..",
                    "com.northgate.insurance.platform..");

    /**
     * Only the read-only REST adapter authorizes callers, through the public
     * identity and user APIs (ADR 0004). Projection logic, persistence and
     * messaging never know about users or permissions.
     */
    @ArchTest
    static final ArchRule onlyTheWebAdapterUsesIdentity = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection..")
            .and().resideOutsideOfPackage("com.northgate.insurance.projection.internal.adapter.in.web..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.northgate.insurance.identity..",
                    "com.northgate.insurance.user..");

    /**
     * The RabbitMQ transport (ADR 0004) is confined to the inbound messaging
     * adapter and its wiring; the application layer, persistence adapters and
     * models stay transport independent.
     */
    @ArchTest
    static final ArchRule messagingTransportIsConfinedToTheInboundAdapter = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection..")
            .and().resideOutsideOfPackages(
                    "com.northgate.insurance.projection.internal.adapter.in.messaging..",
                    "com.northgate.insurance.projection.internal.adapter.configuration..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework.amqp..",
                    "org.springframework.rabbit..",
                    "com.rabbitmq..");

    @ArchTest
    static final ArchRule applicationLayerIsIndependentOfAdaptersAndPersistence = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection.internal.application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.northgate.insurance.projection.internal.adapter..",
                    "jakarta.persistence..",
                    "org.springframework.jdbc..",
                    "tools.jackson..",
                    "com.fasterxml.jackson..");

    @ArchTest
    static final ArchRule applicationModelsArePure = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection.internal.application.models..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..");

    @ArchTest
    static final ArchRule nobodyOutsideUsesProjectionInternals = noClasses()
            .that().resideOutsideOfPackage("com.northgate.insurance.projection..")
            .should().dependOnClassesThat().resideInAPackage("com.northgate.insurance.projection.internal..");

    @ArchTest
    static final ArchRule projectionNeverEmitsEventsOrUsesTheOutbox = noClasses()
            .that().resideInAPackage("com.northgate.insurance.projection..")
            .should().dependOnClassesThat().haveFullyQualifiedName(
                    "com.northgate.insurance.shared.messaging.OutboxRepositoryInterface")
            .orShould().dependOnClassesThat().haveFullyQualifiedName(
                    "com.northgate.insurance.shared.events.EventProcessorInterface")
            .orShould().dependOnClassesThat().haveFullyQualifiedName(
                    "com.northgate.insurance.shared.interfaces.DomainEventInterface");
}
