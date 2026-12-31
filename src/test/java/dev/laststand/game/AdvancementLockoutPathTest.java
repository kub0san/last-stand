package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The lockout pack must target the level-root datapacks folder the server scans (#145). */
class AdvancementLockoutPathTest {

    @Test
    void packDirectoryIsUnderLevelRootDatapacks() {
        Path levelRoot = Path.of("server", "world");
        Path pack = AdvancementLockout.packDir(levelRoot);
        assertTrue(pack.endsWith(Path.of("datapacks", "laststand-lockout")), pack.toString());
        assertTrue(pack.startsWith(levelRoot), pack.toString());
    }
}
