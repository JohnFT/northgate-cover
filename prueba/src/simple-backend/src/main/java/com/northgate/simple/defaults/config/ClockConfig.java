package com.northgate.simple.defaults.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /** Business dates are evaluated in UTC, like the current backend. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
