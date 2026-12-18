package com.northgate.simple;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.util.List;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import org.junit.jupiter.api.Test;

/**
 * Folder rules: inside a module v1 → base → common, never backwards; between
 * modules only common is shared; shared depends on no module.
 */
class ArchitectureTest {

    static final String ROOT = "com.northgate.simple";
    static final List<String> MODULES = List.of("quotation", "policy", "ledger", "rating", "identity");

    static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT);

    @Test
    void commonDoesNotDependOnApiLayers() {
        noClasses().that().resideInAPackage(ROOT + ".*.common..")
                .should().dependOnClassesThat().resideInAnyPackage(ROOT + ".*.base..", ROOT + ".*.v1..")
                .check(CLASSES);
    }

    @Test
    void baseDoesNotDependOnVersions() {
        noClasses().that().resideInAPackage(ROOT + ".*.base..")
                .should().dependOnClassesThat().resideInAPackage(ROOT + ".*.v1..")
                .check(CLASSES);
    }

    @Test
    void modulesOnlyShareTheirCommonPart() {
        for (String module : MODULES) {
            for (String other : MODULES) {
                if (!module.equals(other)) {
                    noClasses().that().resideInAPackage(ROOT + "." + module + "..")
                            .should().dependOnClassesThat().resideInAnyPackage(
                                    ROOT + "." + other + ".base..", ROOT + "." + other + ".v1..")
                            .check(CLASSES);
                }
            }
        }
    }

    @Test
    void sharedDependsOnNoModule() {
        noClasses().that().resideInAPackage(ROOT + ".shared..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        MODULES.stream().map(m -> ROOT + "." + m + "..").toArray(String[]::new))
                .check(CLASSES);
    }
}
