package dev.laststand.pack;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackStatus;
import org.junit.jupiter.api.Test;

class PackManagerLoadedTest {
    @Test
    void successfulLoadsAddAndFailuresRemove() {
        Set<UUID> loaded = new HashSet<>();
        UUID id = UUID.randomUUID();

        PackManager.applyStatus(loaded, id, ResourcePackStatus.SUCCESSFULLY_LOADED);
        assertTrue(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.FAILED_DOWNLOAD);
        assertFalse(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.SUCCESSFULLY_LOADED);
        assertTrue(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.DECLINED);
        assertFalse(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.SUCCESSFULLY_LOADED);
        assertTrue(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.INVALID_URL);
        assertFalse(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.SUCCESSFULLY_LOADED);
        assertTrue(loaded.contains(id));

        PackManager.applyStatus(loaded, id, ResourcePackStatus.FAILED_RELOAD);
        assertFalse(loaded.contains(id));
    }
}
