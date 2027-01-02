package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapPackageArchiveTest {

    private static final String ID = "dockyard";
    private static final String YAML = "schema: 1\nid: dockyard\nworld:\n  name: laststand_dockyard\n";

    @TempDir
    Path root;

    private MapPackageService service(Path dataFolder) {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(dataFolder.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("test-map-packages"));
        return new MapPackageService(plugin, new MapCatalog(plugin));
    }

    private Path sourceMaps(String id) throws IOException {
        Path maps = root.resolve("source").resolve("maps");
        Path dir = maps.resolve(id);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("map.yml"), YAML.replace(ID, id), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("pristine.zip"), "pristine-bytes", StandardCharsets.UTF_8);
        Path world = dir.resolve("world");
        Files.createDirectories(world.resolve("region"));
        Files.writeString(world.resolve("level.dat"), "level-bytes");
        Files.writeString(world.resolve("region").resolve("r.0.0.mca"), "region-bytes");
        Files.writeString(world.resolve("session.lock"), "lock");
        Files.createDirectories(dir.resolve("history"));
        Files.writeString(dir.resolve("history").resolve("map-1.yml"), "old-yaml");
        Files.writeString(dir.resolve("map.yml.tmp-7"), "half-yaml");
        Files.writeString(dir.resolve("scratch.tmp"), "scratch");
        return maps;
    }

    private Path singleExportZip(Path dataFolder) throws IOException {
        try (Stream<Path> files = Files.list(dataFolder.resolve("map-exports"))) {
            List<Path> zips = files.filter(Files::isRegularFile).toList();
            assertEquals(1, zips.size(), "expected exactly one export zip: " + zips);
            return zips.get(0);
        }
    }

    private static Set<String> entryNames(Path zip) throws IOException {
        try (ZipFile file = new ZipFile(zip.toFile())) {
            return file.stream().map(ZipEntry::getName).collect(java.util.stream.Collectors.toSet());
        }
    }

    private static List<String> stagingDirs(Path mapsDir) throws IOException {
        if (!Files.isDirectory(mapsDir)) return List.of();
        try (Stream<Path> dirs = Files.list(mapsDir)) {
            return dirs.filter(p -> p.getFileName().toString().startsWith(".import-")).map(Path::toString).toList();
        }
    }

    /** Places a shared package in the importing server's exports directory and returns its token. */
    private String stageForImport(Path zip, Path targetData) throws IOException {
        Path exports = targetData.resolve("map-exports");
        Files.createDirectories(exports);
        Files.copy(zip, exports.resolve(zip.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return zip.getFileName().toString();
    }

    @FunctionalInterface
    private interface ZipWriter {
        void write(ZipOutputStream out) throws IOException;
    }

    private Path makeZip(String name, ZipWriter writer) throws IOException {
        Path exports = root.resolve("target").resolve("map-exports");
        Files.createDirectories(exports);
        Path zip = exports.resolve(name);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            writer.write(out);
        }
        return zip;
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    @Test
    void roundTripWithoutWorldPreservesConfigAndPristine() throws Exception {
        Path sourceData = root.resolve("source");
        Path targetData = root.resolve("target");
        sourceMaps(ID);

        String result = service(sourceData).export(ID, false);
        assertTrue(result.startsWith("Exported"), result);
        assertTrue(result.contains("bytes"), result);
        Path zip = singleExportZip(sourceData);
        assertTrue(zip.getFileName().toString().matches(ID + "-\\d{8}-\\d{6}-\\d{3}(-\\d+)?\\.zip"),
                zip.getFileName().toString());

        Set<String> names = entryNames(zip);
        assertTrue(names.contains(ID + "/"), names::toString);
        assertTrue(names.contains(ID + "/map.yml"), names::toString);
        assertTrue(names.contains(ID + "/pristine.zip"), names::toString);
        assertFalse(names.stream().anyMatch(n -> n.startsWith(ID + "/world/")), names::toString);
        assertFalse(names.stream().anyMatch(n -> n.contains("history") || n.contains(".tmp")
                || n.contains("session.lock")), names::toString);

        String imported = service(targetData).importPackage(stageForImport(zip, targetData), null);
        assertTrue(imported.startsWith("Imported"), imported);
        Path dest = targetData.resolve("maps").resolve(ID);
        assertTrue(Files.isRegularFile(dest.resolve("map.yml")));
        assertEquals(YAML, Files.readString(dest.resolve("map.yml"), StandardCharsets.UTF_8));
        assertArrayEquals("pristine-bytes".getBytes(StandardCharsets.UTF_8),
                Files.readAllBytes(dest.resolve("pristine.zip")));
        assertFalse(Files.exists(dest.resolve("world")));
        assertFalse(Files.exists(dest.resolve("history")));
        assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty());
    }

    @Test
    void roundTripWithWorldIncludesWorldButNotSessionLock() throws Exception {
        Path sourceData = root.resolve("source");
        Path targetData = root.resolve("target");
        sourceMaps(ID);

        assertTrue(service(sourceData).export(ID, true).startsWith("Exported"));
        Path zip = singleExportZip(sourceData);
        Set<String> names = entryNames(zip);
        assertTrue(names.contains(ID + "/world/level.dat"), names::toString);
        assertTrue(names.contains(ID + "/world/region/r.0.0.mca"), names::toString);
        assertFalse(names.stream().anyMatch(n -> n.contains("session.lock")), names::toString);
        assertFalse(names.stream().anyMatch(n -> n.contains(".tmp") || n.contains("history")), names::toString);

        assertTrue(service(targetData).importPackage(stageForImport(zip, targetData), null).startsWith("Imported"));
        Path dest = targetData.resolve("maps").resolve(ID);
        assertEquals("level-bytes", Files.readString(dest.resolve("world").resolve("level.dat")));
        assertEquals("region-bytes",
                Files.readString(dest.resolve("world").resolve("region").resolve("r.0.0.mca")));
        assertFalse(Files.exists(dest.resolve("world").resolve("session.lock")));
        assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty());
    }

    @Test
    void exportsGetUniqueFilenames() throws Exception {
        Path sourceData = root.resolve("source");
        sourceMaps(ID);
        MapPackageService service = service(sourceData);
        assertTrue(service.export(ID, false).startsWith("Exported"));
        assertTrue(service.export(ID, false).startsWith("Exported"));
        try (Stream<Path> files = Files.list(sourceData.resolve("map-exports"))) {
            List<String> names = files.map(p -> p.getFileName().toString()).sorted().toList();
            assertEquals(2, names.size(), names::toString);
            assertNotEquals(names.get(0), names.get(1));
        }
    }

    @Test
    void importRefusesExistingFolderOrRegistryId() throws Exception {
        Path sourceData = root.resolve("source");
        Path targetData = root.resolve("target");
        sourceMaps(ID);
        service(sourceData).export(ID, false);
        String file = stageForImport(singleExportZip(sourceData), targetData);

        Path existing = targetData.resolve("maps").resolve(ID);
        Files.createDirectories(existing);
        Files.writeString(existing.resolve("map.yml"), YAML);
        MapPackageService importer = service(targetData);
        String result = importer.importPackage(file, null);
        assertTrue(result.contains("already exists"), result);
        assertEquals(YAML, Files.readString(existing.resolve("map.yml")));
        assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty());

        Files.delete(existing.resolve("map.yml"));
        Files.delete(existing);
        result = importer.importPackage(file, id -> ID.equals(id));
        assertTrue(result.contains("already exists"), result);
        assertFalse(Files.exists(existing));
        assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty());
    }

    @Test
    void importRefusesTraversalAndAbsoluteEntries() throws Exception {
        Path targetData = root.resolve("target");
        MapPackageService importer = service(targetData);
        List<String> attacks = List.of("../escape.txt", ID + "/../escape.txt", "/etc/passwd",
                "C:/evil.txt", ID + "\\..\\escape.txt", "\\evil.txt");
        for (int i = 0; i < attacks.size(); i++) {
            String attack = attacks.get(i);
            Path zip = makeZip("attack-" + i + ".zip", out -> {
                put(out, ID + "/map.yml", YAML);
                put(out, attack, "evil");
            });
            String result = importer.importPackage(zip.getFileName().toString(), null);
            assertTrue(result.startsWith("Import failed:") && result.contains("Refusing"), result);
            assertFalse(Files.exists(root.resolve("escape.txt")), attack);
            assertFalse(Files.exists(targetData.resolve("maps").resolve(ID)));
            assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty(), attack);
        }
    }

    @Test
    void importRefusesBadTopLevelLayout() throws Exception {
        Path targetData = root.resolve("target");
        MapPackageService importer = service(targetData);
        List<ZipWriter> layouts = List.of(
                out -> put(out, "map.yml", YAML), // no single <id>/ folder
                out -> { put(out, "a/map.yml", YAML); put(out, "b/map.yml", YAML); }, // two roots
                out -> put(out, "Bad Id/map.yml", YAML), // invalid id
                out -> put(out, ID + "/pristine.zip", "pristine"), // missing map.yml
                out -> put(out, ID + "/map.yml", "no id field\n")); // missing id
        for (int i = 0; i < layouts.size(); i++) {
            Path zip = makeZip("layout-" + i + ".zip", layouts.get(i));
            String result = importer.importPackage(zip.getFileName().toString(), null);
            assertTrue(result.startsWith("Import failed:"), result);
            assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty(), result);
        }
        assertFalse(Files.exists(targetData.resolve("maps").resolve(ID)));
    }

    @Test
    void importRefusesMismatchedMapYmlIdAndCleansStaging() throws Exception {
        Path targetData = root.resolve("target");
        Path zip = makeZip("mismatch.zip", out -> put(out, ID + "/map.yml",
                YAML.replace("id: dockyard", "id: other")));
        String result = service(targetData).importPackage(zip.getFileName().toString(), null);
        assertTrue(result.contains("declares id 'other'"), result);
        assertFalse(Files.exists(targetData.resolve("maps").resolve(ID)));
        assertTrue(stagingDirs(targetData.resolve("maps")).isEmpty());
    }

    @Test
    void importTokenIsRestrictedToSingleSafeZipFilename() throws Exception {
        assertTrue(MapPackageArchive.isSafeExportFileName("dockyard-20270102-120000-123.zip"));
        for (String bad : List.of("../evil.zip", "sub/evil.zip", "sub\\evil.zip", "..zip",
                "notes.txt", ".hidden.zip", "C:evil.zip", "", " ")) {
            assertFalse(MapPackageArchive.isSafeExportFileName(bad), bad);
        }
        String result = service(root.resolve("target")).importPackage("../evil.zip", null);
        assertTrue(result.startsWith("Invalid package file"), result);
    }

    @Test
    void declaredIdAcceptsQuotedValuesAndComments() throws Exception {
        Path targetData = root.resolve("target");
        Path zip = makeZip("quoted.zip", out -> put(out, ID + "/map.yml",
                "schema: 1\nid: \"dockyard\" # comment\nworld:\n  name: laststand_dockyard\n"));
        assertTrue(service(targetData).importPackage(zip.getFileName().toString(), null).startsWith("Imported"));
        assertTrue(Files.isRegularFile(targetData.resolve("maps").resolve(ID).resolve("map.yml")));
    }

    @Test
    void exportRequiresExistingMapFolder() throws Exception {
        String result = service(root.resolve("source")).export("missing", false);
        assertTrue(result.contains("No map folder found"), result);
        assertFalse(Files.exists(root.resolve("source").resolve("map-exports")));
    }
}
