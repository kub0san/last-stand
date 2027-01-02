package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapWorldZipperTest {

    @TempDir
    Path temp;

    @Test
    void zipsUnderSingleRootExcludingSessionLockAndUnzipsBack() throws Exception {
        Path source = temp.resolve("laststand_lab");
        Files.createDirectories(source.resolve("region"));
        Files.writeString(source.resolve("level.dat"), "level-data");
        Files.writeString(source.resolve("session.lock"), "lock");
        Files.writeString(source.resolve("laststand-map.id"), "lab");
        byte[] regionBytes = "mca-bytes".getBytes(StandardCharsets.UTF_8);
        Files.write(source.resolve("region").resolve("r.0.0.mca"), regionBytes);

        Path zip = temp.resolve("pristine.zip");
        int entries = MapWorldZipper.zipWorld(source, "laststand_lab", zip);
        assertTrue(entries > 0);
        assertTrue(Files.isRegularFile(zip));

        Path restored = temp.resolve("restored");
        MapWorldSupport.unzip(zip, restored);

        // unzip unwraps the single top-level folder, so world files sit at the restore root.
        assertTrue(Files.isRegularFile(restored.resolve("level.dat")));
        assertTrue(Files.isRegularFile(restored.resolve("laststand-map.id")));
        assertTrue(Files.isRegularFile(restored.resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(restored.resolve("session.lock")), "live session.lock must not be archived");
        assertArrayEquals(regionBytes,
                Files.readAllBytes(restored.resolve("region").resolve("r.0.0.mca")));
    }
}
