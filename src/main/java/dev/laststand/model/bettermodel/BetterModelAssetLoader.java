package dev.laststand.model.bettermodel;

import dev.laststand.model.ModelId;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * Discovers {@code .bbmodel} assets and extracts bundled defaults into the server data folder.
 *
 * <p>Layout: {@code <modelsDir>/<namespace>/<value>.bbmodel}. The parent directory is the
 * namespace, the file name (minus {@code .bbmodel}) is the value. Discovery is deterministic
 * (sorted by id) and rejects duplicate ids and duplicate flattened BetterModel names within the
 * scanned tree. External files are the operational source; bundled defaults are copied out and
 * outdated copies are refreshed on every run, while admin edits are preserved.</p>
 */
public final class BetterModelAssetLoader {

    /** Bundled default models, relative to the plugin's {@code models/} folder. */
    public static final List<String> BUNDLED = List.of(
            "laststand/zombie_walker.bbmodel",
            "laststand/zombie_climber.bbmodel",
            "laststand/zombie_runner.bbmodel",
            "laststand/zombie_bomber.bbmodel",
            "laststand/zombie_boss.bbmodel",
            "laststand/zombie_crawler.bbmodel",
            "laststand/zombie_armored.bbmodel",
            "laststand/zombie_spitter.bbmodel",
            "laststand/zombie_boomer.bbmodel",
            "laststand/zombie_toxic.bbmodel",
            "laststand/zombie_longarm.bbmodel",
            "laststand/zombie_riot.bbmodel",
            "laststand/zombie_flamer.bbmodel",
            "laststand/zombie_electric.bbmodel",
            "laststand/zombie_guardian.bbmodel",
            "laststand/flame_jet.bbmodel",
            "laststand/explosion_blast.bbmodel",
            "laststand/muzzle_flash.bbmodel",
            "laststand/impact_spark.bbmodel",
            "laststand/bandage_wrap.bbmodel",
            "laststand/tracer_m9.bbmodel",
            "laststand/tracer_m1911.bbmodel",
            "laststand/tracer_skorpion.bbmodel",
            "laststand/sentry_gun.bbmodel",
            "laststand/tripmine.bbmodel",
            "laststand/floodlight.bbmodel");

    private static final String EXTENSION = ".bbmodel";

    private static final String MANIFEST = ".bundled.properties";

    private BetterModelAssetLoader() {
    }

    /**
     * One discovered asset: its id, raw bytes, and where it came from. The byte array is copied in
     * and cloned out, so the asset cannot be mutated through either reference.
     */
    public record DiscoveredAsset(ModelId id, byte[] bytes, Path source) {

        public DiscoveredAsset {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(bytes, "bytes");
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    /**
     * Maps an asset's {@code modelsDir}-relative path (e.g. {@code jjk/x.bbmodel}) to its classpath
     * path under {@code src/main/resources} (e.g. {@code models/jjk/x.bbmodel}).
     */
    static String resourcePath(String relative) {
        return "models/" + relative;
    }

    /**
     * Scans {@code modelsDir} for {@code .bbmodel} files and returns them sorted by id.
     *
     * @throws IllegalArgumentException if two files resolve to the same id or flattened name
     */
    public static List<DiscoveredAsset> discover(Path modelsDir) throws IOException {
        if (!Files.isDirectory(modelsDir)) return List.of();

        List<Path> files = new ArrayList<>();
        try (var walk = Files.walk(modelsDir)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(EXTENSION))
                    .forEach(files::add);
        }

        Map<ModelId, Path> seen = new HashMap<>();
        Map<String, Path> seenFlat = new HashMap<>();
        List<DiscoveredAsset> assets = new ArrayList<>(files.size());
        for (Path file : files) {
            Path parent = file.getParent();
            String namespace = parent == null ? "" : parent.getFileName().toString();
            String fileName = file.getFileName().toString();
            String value = fileName.substring(0, fileName.length() - EXTENSION.length());
            ModelId id = new ModelId(namespace, value);
            Path previous = seen.putIfAbsent(id, file);
            if (previous != null) {
                throw new IllegalArgumentException(
                        "Duplicate model id: " + id + " (" + previous + " and " + file + ")");
            }
            String flat = id.betterModelName();
            Path previousFlat = seenFlat.putIfAbsent(flat, file);
            if (previousFlat != null) {
                throw new IllegalArgumentException(
                        "Duplicate BetterModel name: " + flat + " (" + previousFlat + " and " + file + ")");
            }
            assets.add(new DiscoveredAsset(id, Files.readAllBytes(file), file));
        }

        assets.sort(Comparator.comparing(a -> a.id().toString()));
        return assets;
    }

    /**
     * Copies bundled default resources into {@code modelsDir}, replacing outdated copies. A file the
     * admin edited since the last extraction is left alone; a file with no recorded hash (older
     * plugin versions) is backed up to {@code <name>.bak} and replaced. Returns the number of files
     * written.
     *
     * <p>The entries are relative to {@code modelsDir}; resource lookups add the {@code models/}
     * classpath root (see {@link #resourcePath(String)}).</p>
     */
    public static int extractBundled(JavaPlugin plugin, Path modelsDir, List<String> resources)
            throws IOException {
        Files.createDirectories(modelsDir);
        Path manifest = modelsDir.resolve(MANIFEST);
        Properties hashes = new Properties();
        if (Files.exists(manifest)) {
            try (InputStream in = Files.newInputStream(manifest)) {
                hashes.load(in);
            }
        }
        int written = 0;
        for (String resource : resources) {
            byte[] bundled;
            try (var in = Objects.requireNonNull(
                    plugin.getResource(resourcePath(resource)), "Missing bundled resource: " + resource)) {
                bundled = in.readAllBytes();
            }
            String newHash = sha1(bundled);
            Path destination = modelsDir.resolve(resource);
            if (Files.exists(destination)) {
                String onDisk = sha1(Files.readAllBytes(destination));
                if (onDisk.equals(newHash)) {
                    hashes.setProperty(resource, newHash);
                    continue;
                }
                String recorded = hashes.getProperty(resource);
                if (recorded != null && !recorded.equals(onDisk)) {
                    plugin.getLogger().warning("[models] keeping edited model " + resource);
                    continue;
                }
                if (recorded == null) {
                    Files.copy(destination, destination.resolveSibling(destination.getFileName() + ".bak"),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.createDirectories(destination.getParent());
            Files.write(destination, bundled);
            hashes.setProperty(resource, newHash);
            written++;
        }
        try (OutputStream out = Files.newOutputStream(manifest)) {
            hashes.store(out, "Hashes of bundled models as last extracted");
        }
        return written;
    }

    private static String sha1(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
