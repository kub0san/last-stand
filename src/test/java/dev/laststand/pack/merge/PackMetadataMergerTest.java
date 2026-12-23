package dev.laststand.pack.merge;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackMetadataMergerTest {

    @Test
    void staticMetadataIsAuthoritative() {
        byte[] meta = "{\"pack\":{}}".getBytes(StandardCharsets.UTF_8);
        byte[] secondary = "{\"pack\":{\"overlays\":{}}}".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(meta, PackMetadataMerger.merge(meta, secondary, null));
    }

    @Test
    void requiresStaticMetadata() {
        assertThrows(IllegalArgumentException.class, () -> PackMetadataMerger.merge(null, null, null));
    }
}
