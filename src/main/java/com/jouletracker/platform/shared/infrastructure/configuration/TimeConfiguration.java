package com.jouletracker.platform.shared.infrastructure.configuration;

import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Provides the configurable application {@link Clock} bean for deterministic period evaluation.
 */
@Configuration
@NullMarked
public class TimeConfiguration {

    @Bean
    public Clock applicationClock(@Value("${application.timezone:America/Lima}") String timezone) {
        return Clock.system(ZoneId.of(timezone));
    }
}
