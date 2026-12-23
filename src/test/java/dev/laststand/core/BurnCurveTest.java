package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BurnCurveTest {
    @Test
    void fadeIsOneAtStartZeroAtEnd() {
        assertEquals(1.0, BurnCurve.fade(40, 40), 1e-9);
        assertEquals(0.0, BurnCurve.fade(0, 40), 1e-9);
    }

    @Test
    void fadeIsMonotonic() {
        double previous = 1.0;
        for (long remaining = 40; remaining >= 0; remaining--) {
            double fade = BurnCurve.fade(remaining, 40);
            assertTrue(fade <= previous, "fade must never rise as the burn runs out");
            previous = fade;
        }
    }

    @Test
    void handlesExpiredAndOverlongTicks() {
        assertEquals(0.0, BurnCurve.fade(-5, 40), 1e-9);
        assertEquals(1.0, BurnCurve.fade(99, 40), 1e-9);
        assertEquals(0.0, BurnCurve.fade(10, 0), 1e-9); // no duration, no indicator
    }
}
