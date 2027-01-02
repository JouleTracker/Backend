package com.jouletracker.platform.shared.infrastructure.configuration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("TimeConfiguration Tests")
class TimeConfigurationTest {

    private final TimeConfiguration timeConfiguration = new TimeConfiguration();

    @Test
    @DisplayName("Should create clock configured with America/Lima zone")
    void shouldCreateClockWithAmericaLimaZone() {
        Clock clock = timeConfiguration.applicationClock("America/Lima");

        assertNotNull(clock);
        assertEquals(ZoneId.of("America/Lima"), clock.getZone());
    }

    @Test
    @DisplayName("Should create clock configured with UTC zone")
    void shouldCreateClockWithUtcZone() {
        Clock clock = timeConfiguration.applicationClock("UTC");

        assertNotNull(clock);
        assertEquals(ZoneId.of("UTC"), clock.getZone());
    }
}
