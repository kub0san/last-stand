package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The physical map folder must equal the YAML id (#130). */
class MapRegistryFolderTest {

    @Test
    void folderMustMatchIdExactly() {
        assertTrue(MapRegistry.folderMatchesId("testmap", "testmap"));
        // The reported footgun: folder foo/ containing id: bar.
        assertFalse(MapRegistry.folderMatchesId("foo", "bar"));
        // Case differences also break id-derived folder resolution on case-sensitive hosts.
        assertFalse(MapRegistry.folderMatchesId("TestMap", "testmap"));
        assertFalse(MapRegistry.folderMatchesId(null, "testmap"));
    }
}
