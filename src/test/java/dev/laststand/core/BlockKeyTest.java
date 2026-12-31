package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BlockKeyTest {
    @Test
    void roundTripsAcrossTheValidDomain() {
        int[][] coords = {
                {0, 0, 0},
                {-1, -1, -1},
                {-0x2000000, -2048, -0x2000000},
                {0x1FFFFFF, 2047, 0x1FFFFFF},
                {12345, 64, -67890}
        };
        for (int[] c : coords) {
            long key = BlockKey.pack(c[0], c[1], c[2]);
            assertEquals(c[0], BlockKey.unpackX(key));
            assertEquals(c[1], BlockKey.unpackY(key));
            assertEquals(c[2], BlockKey.unpackZ(key));
        }
    }

    @Test
    void rejectsCoordinatesOutsideTheDomainInsteadOfWrapping() {
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(0x2000000, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(-0x2000001, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(0, 2048, 0));
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(0, -2049, 0));
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(0, 0, 0x2000000));
        assertThrows(IllegalArgumentException.class, () -> BlockKey.pack(0, 0, -0x2000001));
    }
}
