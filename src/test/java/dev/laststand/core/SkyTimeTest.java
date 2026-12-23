package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SkyTimeTest {
    @Test
    void sunsetInterpolatesAndClamps() {
        assertEquals(1000, SkyTime.at(0, 80, SkyTime.DAY, SkyTime.DUSK_END));
        assertEquals(6500, SkyTime.at(40, 80, SkyTime.DAY, SkyTime.DUSK_END));
        assertEquals(12000, SkyTime.at(80, 80, SkyTime.DAY, SkyTime.DUSK_END));
        assertEquals(1000, SkyTime.at(-5, 80, SkyTime.DAY, SkyTime.DUSK_END));
        assertEquals(12000, SkyTime.at(200, 80, SkyTime.DAY, SkyTime.DUSK_END));
    }

    @Test
    void sunriseReachesDawn() {
        assertEquals(18000, SkyTime.at(0, 120, SkyTime.NIGHT, SkyTime.SUNRISE_END));
        assertEquals(20700, SkyTime.at(60, 120, SkyTime.NIGHT, SkyTime.SUNRISE_END));
        assertEquals(23400, SkyTime.at(120, 120, SkyTime.NIGHT, SkyTime.SUNRISE_END));
    }
}
