package dev.laststand.boot;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Integration spike: boots a real Paper server in a temporary directory with the freshly built
 * LastStand jar and verifies plugin enable/disable behavior end to end.
 *
 * Artifact resolution: Paper always uses the paperclip bootstrap (cache + PaperMC fill v3 API);
 * plugins use verified downloads for reproducible local and CI runs:
 * - Paper:        build/it-cache/paper-26.3.jar, else PaperMC fill v3 API (sha256 verified)
 * - PacketEvents: full shaded plugin jar from the GitHub release (sha256 verified)
 * - BetterModel:  bettermodel-3.9.0-paper.jar from the GitHub release (sha256 verified)
 *
 * Run explicitly via {@code ./gradlew integrationTest} — never part of {@code check}.
 */
class PluginBootIT {
    private static final String PAPER_VERSION = "26.3";
    private static final Path CACHE = Path.of("build", "it-cache");
    /** Pinned Paper build (2026-12-23): upstream "latest" must not break CI without a repo
     *  change (#210). Override LASTSTAND_PAPER_BUILD to refresh deliberately. */
    private static final int PAPER_BUILD = Integer.parseInt(
            System.getenv().getOrDefault("LASTSTAND_PAPER_BUILD", "278"));
    private static final String PAPER_URL =
            "https://fill-data.papermc.io/v1/objects/4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80/paper-26.3-278.jar";
    private static final String PAPER_SHA256 =
            "4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80";

    private static final String MARKER_ENABLING = "[LastStand] Enabling LastStand";
    private static final String MARKER_ACTIVE_MAP = "Active map: ";
    private static final String MARKER_SETUP_MODE = "Last Stand is not set up yet";
    private static final String MARKER_DISABLING = "[LastStand] Disabling LastStand";
    private static final String MARKER_SERVER_DONE = "Done (";
    private static final List<String> FAILURE_MARKERS = List.of(
            "Lobby setup error",
            "Could not initialise map world provider",
            "No valid map found",
            "Could not load map world for ",
            "PacketEvents integration failed");

    private static final Duration BOOT_DEADLINE = Duration.ofMinutes(10);
    private static final Duration STEP_DEADLINE = Duration.ofMinutes(3);
    private static final Duration STOP_DEADLINE = Duration.ofMinutes(2);

    private record ConsoleStep(String command, String marker) {}

    record BootResult(int exitCode, List<String> lines) {
        String tail() {
            int from = Math.max(0, lines.size() - 40);
            return String.join("\n", lines.subList(from, lines.size()));
        }
    }

    // ---------------------------------------------------------------- setup mode + setup command

    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void freshServerEntersSetupModeAndSetupCommandBootsTheRuntime(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, null);
        BootResult result = boot(serverDir, new ConsoleStep("laststand setup", MARKER_ACTIVE_MAP));

        assertAll(
                () -> assertEquals(0, result.exitCode(), "clean shutdown expected\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_ENABLING)),
                        "plugin enable marker missing\n" + result.tail()),
                () -> assertTrue(containsLine(result.lines(), MARKER_SETUP_MODE),
                        "fresh server must boot into setup mode\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_ACTIVE_MAP)),
                        "setup command did not boot the runtime (Active map marker missing)\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_SERVER_DONE)),
                        "server 'Done' marker missing\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_DISABLING)),
                        "clean disable marker missing\n" + result.tail()),
                () -> assertTrue(FAILURE_MARKERS.stream().noneMatch(m -> containsLine(result.lines(), m)),
                        "unexpected enable failure marker\n" + result.tail()));
    }

    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void studioCreateAndValidateCommandsWorkOnRealServer(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, null);
        BootResult result = boot(serverDir,
                new ConsoleStep("laststand setup", MARKER_ACTIVE_MAP),
                new ConsoleStep("laststand maps create itlab blank", "Created map 'itlab'"),
                new ConsoleStep("laststand maps validate itlab", "PASS: itlab"),
                new ConsoleStep("laststand maps snapshot warehouse", "Snapshot saved"),
                new ConsoleStep("laststand maps clone itlab itclone", "Cloned 'itlab' into 'itclone'"),
                new ConsoleStep("laststand maps delete itclone --confirm itclone", "Deleted map 'itclone'"));

        Path createdMap = serverDir.resolve("plugins/LastStand/maps/itlab/map.yml");
        Path snapshotZip = serverDir.resolve("plugins/LastStand/maps/warehouse/pristine.zip");
        Path deletedClone = serverDir.resolve("plugins/LastStand/maps/itclone");
        assertAll(
                () -> assertEquals(0, result.exitCode(), "clean shutdown expected\n" + result.tail()),
                () -> assertTrue(Files.isRegularFile(createdMap), "maps create must write maps/itlab/map.yml"),
                () -> assertTrue(Files.readString(createdMap).contains("id: itlab"),
                        "created template must carry the substituted id"),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains("PASS: itlab")),
                        "validate must report PASS for the created map\n" + result.tail()),
                () -> assertTrue(Files.isRegularFile(snapshotZip) && snapshotZip.toFile().length() > 0,
                        "snapshot must write a non-empty pristine.zip"),
                () -> assertFalse(Files.exists(deletedClone), "delete must remove the cloned map folder"),
                () -> assertTrue(result.lines().stream().noneMatch(l -> l.contains("Snapshot failed")),
                        "snapshot must not fail\n" + result.tail()),
                () -> assertTrue(result.lines().stream().noneMatch(l -> l.contains("Command failed")),
                        "no command may throw on the real server\n" + result.tail()),
                () -> assertTrue(FAILURE_MARKERS.stream().noneMatch(m -> containsLine(result.lines(), m)),
                        "unexpected enable failure marker\n" + result.tail()));
    }

    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void mapPackageExportImportRoundTripOnRealServer(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, null);
        BootResult exported = boot(serverDir,
                new ConsoleStep("laststand setup", MARKER_ACTIVE_MAP),
                new ConsoleStep("laststand maps create itlab blank", "Created map 'itlab'"),
                new ConsoleStep("laststand maps export itlab", "Exported 'itlab'"),
                new ConsoleStep("laststand maps delete itlab --confirm itlab", "Deleted map 'itlab'"));

        Path exportsDir = serverDir.resolve("plugins/LastStand/map-exports");
        List<Path> archives;
        try (var files = Files.list(exportsDir)) {
            archives = files.filter(p -> p.getFileName().toString().startsWith("itlab-")
                            && p.getFileName().toString().endsWith(".zip"))
                    .toList();
        }
        assertEquals(1, archives.size(), "export must write exactly one itlab zip\n" + exported.tail());
        assertFalse(Files.exists(serverDir.resolve("plugins/LastStand/maps/itlab")),
                "delete must remove the local map before re-importing");

        // Same serverDir: map-exports/ and persisted config survive; assembleServer refreshes the jars.
        BootResult imported = boot(serverDir,
                new ConsoleStep("laststand maps import " + archives.get(0).getFileName(), "Imported map 'itlab'"),
                new ConsoleStep("laststand maps validate itlab", "PASS: itlab"));

        Path restored = serverDir.resolve("plugins/LastStand/maps/itlab/map.yml");
        assertAll(
                () -> assertEquals(0, exported.exitCode(), "export boot clean shutdown\n" + exported.tail()),
                () -> assertEquals(0, imported.exitCode(), "import boot clean shutdown\n" + imported.tail()),
                () -> assertTrue(Files.isRegularFile(restored), "import must recreate maps/itlab/map.yml"),
                () -> assertTrue(Files.readString(restored).contains("id: itlab")),
                () -> assertTrue(imported.lines().stream().anyMatch(l -> l.contains("Imported map 'itlab'")),
                        imported.tail()),
                () -> assertTrue(imported.lines().stream().anyMatch(l -> l.contains("PASS: itlab")),
                        imported.tail()),
                () -> assertTrue(exported.lines().stream().noneMatch(l -> l.contains("Command failed")),
                        "export boot must not log command exceptions\n" + exported.tail()),
                () -> assertTrue(imported.lines().stream().noneMatch(l -> l.contains("Command failed")),
                        "import boot must not log command exceptions\n" + imported.tail()));
    }

    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void blankLobbyWorldStaysInSetupModeInsteadOfDisabling(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, """
                lobby:
                  world: ""
                """);
        BootResult result = boot(serverDir);

        assertAll(
                () -> assertEquals(0, result.exitCode(), "clean shutdown expected\n" + result.tail()),
                () -> assertTrue(containsLine(result.lines(), MARKER_SETUP_MODE),
                        "expected setup-mode marker\n" + result.tail()),
                () -> assertTrue(result.lines().stream().noneMatch(l -> l.contains(MARKER_ACTIVE_MAP)),
                        "runtime must not start before setup\n" + result.tail()),
                () -> assertTrue(FAILURE_MARKERS.stream().noneMatch(m -> containsLine(result.lines(), m)),
                        "setup mode must not log fatal enable failures\n" + result.tail()));
    }

    // ---------------------------------------------------------------- server assembly

    private static void assembleServer(Path serverDir, String configOverride) throws Exception {
        Path plugins = serverDir.resolve("plugins");
        Files.createDirectories(plugins.resolve("LastStand").resolve("maps").resolve("testmap"));

        Files.writeString(serverDir.resolve("eula.txt"), "eula=true\n");
        Files.writeString(serverDir.resolve("server.properties"), """
                server-port=%d
                online-mode=false
                sync-chunk-writes=false
                generate-structures=false
                """.formatted(freePort()));

        Files.copy(resolvePaper(), serverDir.resolve("paper.jar"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(resolvePacketEvents(), plugins.resolve("packetevents.jar"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(resolveBetterModel(), plugins.resolve("BetterModel.jar"), StandardCopyOption.REPLACE_EXISTING);

        Path lastStandJar = resolveLastStandJar();
        if (lastStandJar == null) {
            fail("LastStand jar missing in build/libs — run './gradlew integrationTest', which builds it");
        }
        Files.copy(lastStandJar, plugins.resolve(lastStandJar.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);

        try (InputStream in = PluginBootIT.class.getResourceAsStream("/laststand/maps/testmap/map.yml")) {
            assertNotNull(in, "testmap fixture missing from integrationTest resources");
            Files.copy(in, plugins.resolve("LastStand").resolve("maps").resolve("testmap").resolve("map.yml"));
        }

        if (configOverride != null) {
            // Pre-written configs suppress saveDefaultConfig, so the override takes effect verbatim.
            Files.writeString(plugins.resolve("LastStand").resolve("config.yml"), configOverride);
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    // ---------------------------------------------------------------- boot + stop

    private static BootResult boot(Path serverDir, ConsoleStep... steps) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-Xms512m", "-Xmx2G", "-Dfile.encoding=UTF-8",
                        "-jar", "paper.jar", "nogui")
                .directory(serverDir.toFile())
                .redirectErrorStream(true)
                .start();

        List<String> lines = new CopyOnWriteArrayList<>();
        AtomicBoolean reading = new AtomicBoolean(true);
        Thread reader = Thread.ofVirtual().start(() -> readStream(process, lines, reading));

        // Phase 1: wait for full enable (server 'Done') or a controlled enable failure.
        long deadline = System.nanoTime() + BOOT_DEADLINE.toNanos();
        while (System.nanoTime() < deadline) {
            if (processExitTimed(process)) break;
            if (containsLine(lines, MARKER_SERVER_DONE) || FAILURE_MARKERS.stream().anyMatch(m -> containsLine(lines, m))) break;
            Thread.sleep(500);
        }
        // Phase 1b: optional console steps (e.g. run /laststand setup and wait for its marker).
        for (ConsoleStep step : steps) {
            process.getOutputStream().write((step.command() + "\n").getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().flush();
            long stepDeadline = System.nanoTime() + STEP_DEADLINE.toNanos();
            while (System.nanoTime() < stepDeadline) {
                if (processExitTimed(process)) break;
                if (containsLine(lines, step.marker())) break;
                if (FAILURE_MARKERS.stream().anyMatch(m -> containsLine(lines, m))) break;
                Thread.sleep(250);
            }
        }
        // Phase 2: clean stop via the console, then drain the remaining output.
        process.getOutputStream().write("stop\n".getBytes(StandardCharsets.UTF_8));
        process.getOutputStream().flush();
        boolean exited = process.waitFor(STOP_DEADLINE.toSeconds(), TimeUnit.SECONDS);
        reading.set(false);
        saveServerLog(lines);

        if (!exited) {
            process.destroyForcibly();
            fail("server did not exit after 'stop'\n" + tailOf(lines));
        }
        if (!containsLine(lines, MARKER_SERVER_DONE) && FAILURE_MARKERS.stream().noneMatch(m -> containsLine(lines, m))) {
            fail("server did not reach a terminal boot state within " + BOOT_DEADLINE + "\n" + tailOf(lines));
        }
        return new BootResult(process.exitValue(), List.copyOf(lines));
    }

    /** Full console log is kept on disk for post-mortem — assertions only embed the tail. */
    private static void saveServerLog(List<String> lines) {
        try {
            Path logs = Path.of("build", "it-logs");
            Files.createDirectories(logs);
            String caller = StackWalker.getInstance().walk(frames -> frames
                    .skip(2).findFirst().map(f -> f.getMethodName()).orElse("boot"));
            Files.writeString(logs.resolve(caller + ".log"), String.join("\n", lines));
        } catch (IOException ioFailure) {
            // diagnostics only — never fail the test from log persistence
        }
    }

    private static boolean processExitTimed(Process process) {
        try {
            process.exitValue();
            return true;
        } catch (IllegalThreadStateException running) {
            return false;
        }
    }

    private static void readStream(Process process, List<String> lines, AtomicBoolean reading) {
        try (var reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (reading.get() && (line = reader.readLine()) != null) {
                lines.add(line);
            }
        } catch (IOException brokenPipe) {
            // process terminated — expected on shutdown
        }
    }

    private static boolean containsLine(List<String> lines, String marker) {
        return lines.stream().anyMatch(l -> l.contains(marker));
    }

    private static String tailOf(List<String> lines) {
        int from = Math.max(0, lines.size() - 40);
        return String.join("\n", lines.subList(from, lines.size()));
    }

    // ---------------------------------------------------------------- artifact resolution

    /** Resolves the built plugin jar by pattern instead of hardcoding the version (#209). */
    private static Path resolveLastStandJar() throws IOException {
        Path libs = Path.of("build", "libs");
        if (!Files.isDirectory(libs)) return null;
        try (var stream = Files.list(libs)) {
            return stream.filter(p -> {
                String name = p.getFileName().toString();
                return name.startsWith("LastStand-") && name.endsWith(".jar")
                        && !name.endsWith("-sources.jar") && !name.endsWith("-javadoc.jar");
            }).findFirst().orElse(null);
        }
    }

    private static Path resolvePaper() throws Exception {
        // Must be the paperclip bootstrap jar (self-patching), not the patched server jar that
        // run-paper leaves in run/versions/ — the latter needs run/libraries and cannot boot
        // standalone in a temp directory.
        Path cached = CACHE.resolve("paper-" + PAPER_VERSION + "-" + PAPER_BUILD + ".jar");
        if (Files.exists(cached)) return cached;

        String url = PAPER_URL;
        String sha256 = PAPER_SHA256;
        if (PAPER_BUILD != 278) {
            HttpClient http = HttpClient.newHttpClient();
            HttpResponse<String> meta = http.send(
                    HttpRequest.newBuilder(URI.create(
                            "https://fill.papermc.io/v3/projects/paper/versions/" + PAPER_VERSION
                                    + "/builds/" + PAPER_BUILD)).build(),
                    HttpResponse.BodyHandlers.ofString());
            url = extractJsonString(meta.body(), "url");
            sha256 = extractJsonString(meta.body(), "sha256");
        }
        return downloadVerified(null, url, sha256, cached);
    }

    /**
     * The full self-contained shaded plugin jar from the GitHub release. The codemc maven artifact
     * is a thin jar whose manifest Class-Path expects companion jars next to it — not worth
     * replicating; the release jar boots standalone in any plugins/ folder.
     */
    private static Path resolvePacketEvents() throws Exception {
        Path cached = CACHE.resolve("packetevents-spigot-2.15.1.jar");
        if (Files.exists(cached)) return cached;
        return downloadVerified(null,
                "https://github.com/retrooper/packetevents/releases/download/v2.15.1/packetevents-spigot-2.15.1.jar",
                "7574f06ce5bbe2fc6c342c220465eeba4bae95b1aa9765d7ae2c636f370ddd53", cached);
    }

    private static Path resolveBetterModel() throws Exception {
        Path local = Path.of("run", "plugins", "bettermodel-3.9.0-paper.jar");
        if (Files.exists(local)) return local;
        Path cached = CACHE.resolve("bettermodel-3.9.0-paper.jar");
        if (Files.exists(cached)) return cached;
        return downloadVerified(null,
                "https://github.com/toxicity188/BetterModel/releases/download/3.9.0/bettermodel-3.9.0-paper.jar",
                "16649a3179c5d2393b61599ed98cfa28d0c074939d29a7ea2cf5cfac75899f19", cached);
    }

    private static Path downloadVerified(HttpClient supplied, String url, String expectedSha256, Path target)
            throws Exception {
        Files.createDirectories(target.getParent());
        // Redirect.NORMAL is required: release asset URLs redirect to CDN objects, and the
        // default client would otherwise persist the redirect page as the jar.
        HttpClient client = supplied != null ? supplied
                : HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpResponse<Path> response = client.send(
                HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofFile(target));
        Path file = response.body();
        String actual = sha256(file);
        if (!actual.equals(expectedSha256)) {
            Files.deleteIfExists(file); // never leave a corrupt artifact in the cache for the next boot
            fail("checksum mismatch for downloaded artifact " + url + " (got " + actual + ")");
        }
        return file;
    }

    private static String extractJsonString(String json, String key) {
        var matcher = java.util.regex.Pattern
                .compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"")
                .matcher(json);
        assertTrue(matcher.find(), "key '" + key + "' not found in PaperMC fill response: " + json);
        return matcher.group(1);
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
