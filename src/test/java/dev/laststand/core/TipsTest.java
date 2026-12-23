package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TipsTest {
    @Test
    void hintCyclesAndNeverNull() {
        for (int night = -10; night <= 100; night++) {
            String hint = Tips.hint(night);
            assertNotNull(hint);
            assertFalse(hint.isBlank());
        }
        // Find the cycle length without hardcoding the hint count, then check it repeats exactly.
        List<String> cycle = new ArrayList<>();
        while (!cycle.contains(Tips.hint(cycle.size()))) cycle.add(Tips.hint(cycle.size()));
        assertTrue(cycle.size() >= 2, "more than one hint rotates");
        assertEquals(Tips.hint(0), Tips.hint(cycle.size()));
        assertEquals(Tips.hint(1), Tips.hint(cycle.size() + 1));
    }
}
