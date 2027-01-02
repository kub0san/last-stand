package dev.laststand.map.author.we;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class WorldEditBridgeTest {

    @Test
    void unavailableWithoutWorldEditOnTheClasspath() {
        // The plugin never compiles against or shades WorldEdit, so the API is absent in unit tests.
        assertFalse(WorldEditBridge.available());
    }
}
