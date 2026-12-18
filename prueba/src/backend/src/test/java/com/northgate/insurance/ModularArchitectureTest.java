package com.northgate.insurance;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

public class ModularArchitectureTest {
    @Test
    void shouldRespectModuleBoundaries() {
        ApplicationModules
                .of(InsuranceApplication.class)
                .verify();
    }
}
