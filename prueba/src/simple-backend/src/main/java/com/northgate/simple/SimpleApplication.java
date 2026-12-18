package com.northgate.simple;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Simple backend: controller → task → repository, with beans, mappers,
 * marshallers and pure rules. One schema ("simple"), no events in the core.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SimpleApplication {
    public static void main(String[] args) {
        SpringApplication.run(SimpleApplication.class, args);
    }
}
