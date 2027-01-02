package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapConfigStoreTest {

    @TempDir
    File root;

    private final MapDefinition fixture = WarehouseFixture.def();

    private MapConfigStore store(MapConfigStore.DefinitionGate gate,
                                 java.util.function.Function<MapDefinition, List<MapProblem>> check,
                                 int historyLimit) {
        return new MapConfigStore(root, gate, check, Logger.getLogger("test-map-store"), historyLimit);
    }

    private MapConfigStore.DefinitionGate okGate() {
        return file -> fixture;
    }

    private MapConfigStore.DefinitionGate failingGate() {
        return file -> {
            throw new IllegalArgumentException("bad yaml");
        };
    }

    private String mapYml(String id) {
        return new File(root, id + File.separator + "map.yml").getPath();
    }

    private List<File> historyBackups(String id) {
        File history = new File(root, id + File.separator + "history");
        File[] files = history.listFiles((d, name) -> name.startsWith("map-") && name.endsWith(".yml"));
        return files == null ? List.of() : List.of(files);
    }

    @Test
    void validSaveWritesAndSecondSaveBacksUpPrevious() throws Exception {
        MapConfigStore store = store(okGate(), d -> List.of(), 20);

        MapConfigStore.SaveResult first = store.save("m", "version: one");
        assertTrue(first.ok(), first.message());
        assertEquals("version: one", Files.readString(new File(mapYml("m")).toPath()).trim());
        assertTrue(historyBackups("m").isEmpty(), "first save has no previous file to back up");

        MapConfigStore.SaveResult second = store.save("m", "version: two");
        assertTrue(second.ok(), second.message());
        assertEquals("version: two", Files.readString(new File(mapYml("m")).toPath()).trim());
        List<File> backups = historyBackups("m");
        assertEquals(1, backups.size());
        assertEquals("version: one", Files.readString(backups.get(0).toPath()).trim());
    }

    @Test
    void invalidGateLeavesOriginalAndCreatesNoBackup() throws Exception {
        File dir = new File(root, "m");
        assertTrue(dir.mkdirs());
        File target = new File(dir, "map.yml");
        Files.writeString(target.toPath(), "ORIGINAL", StandardCharsets.UTF_8);

        MapConfigStore store = store(failingGate(), d -> List.of(), 20);
        MapConfigStore.SaveResult result = store.save("m", "BAD");

        assertFalse(result.ok());
        assertTrue(result.message().contains("bad yaml"), result.message());
        assertEquals("ORIGINAL", Files.readString(target.toPath()));
        assertTrue(historyBackups("m").isEmpty());
        File[] temps = dir.listFiles((d, name) -> name.startsWith("map.yml.tmp"));
        assertTrue(temps == null || temps.length == 0);
    }

    @Test
    void semanticErrorsRejectWriteAndKeepOriginal() throws Exception {
        File dir = new File(root, "m");
        assertTrue(dir.mkdirs());
        File target = new File(dir, "map.yml");
        Files.writeString(target.toPath(), "ORIGINAL", StandardCharsets.UTF_8);

        MapProblem error = MapProblem.error("x", null, "nope");
        MapConfigStore store = store(okGate(), d -> List.of(error), 20);
        MapConfigStore.SaveResult result = store.save("m", "CANDIDATE");

        assertFalse(result.ok());
        assertEquals(1, result.errors().size());
        assertEquals("ORIGINAL", Files.readString(target.toPath()));
        assertTrue(historyBackups("m").isEmpty());
    }

    @Test
    void undoRestoresNewestBackupAndSnapshotsCurrent() throws Exception {
        MapConfigStore store = store(okGate(), d -> List.of(), 20);
        store.save("m", "one");
        store.save("m", "two");

        MapConfigStore.SaveResult undone = store.undo("m");
        assertTrue(undone.ok(), undone.message());
        assertEquals("one", Files.readString(new File(mapYml("m")).toPath()).trim());

        File history = new File(root, "m" + File.separator + "history");
        File[] safety = history.listFiles((d, name) -> name.startsWith("undo-snapshot-"));
        assertEquals(1, safety.length);
        assertEquals("two", Files.readString(safety[0].toPath()).trim());
    }

    @Test
    void undoWithoutHistoryFailsFriendly() {
        MapConfigStore store = store(okGate(), d -> List.of(), 20);
        MapConfigStore.SaveResult result = store.undo("never");
        assertFalse(result.ok());
        assertTrue(result.message().contains("No edit history"));
    }

    @Test
    void historyIsPrunedToLimit() {
        MapConfigStore store = store(okGate(), d -> List.of(), 2);
        for (int i = 1; i <= 4; i++) {
            assertTrue(store.save("m", "v" + i).ok());
        }
        List<File> backups = historyBackups("m");
        assertEquals(2, backups.size(), "only the newest two backups survive pruning");
    }
}
