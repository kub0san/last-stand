package dev.laststand.model.bettermodel;

import dev.laststand.model.ModelId;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Discovers {@code .bbmodel} assets and extracts bundled defaults into the server data folder.
 *
 * <p>Layout: {@code <modelsDir>/<namespace>/<value>.bbmodel}. The parent directory is the
 * namespace, the file name (minus {@code .bbmodel}) is the value. Discovery is deterministic
 * (sorted by id) and rejects duplicate ids and duplicate flattened BetterModel names within the
 * scanned tree. External files are the operational source; bundled defaults are copied out on
 * first run without overwriting.</p>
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
            "laststand/tracer_m9.bbmodel",
            "laststand/tracer_m1911.bbmodel",
            "laststand/tracer_skorpion.bbmodel");

    private static final String EXTENSION = ".bbmodel";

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
     * Copies bundled default resources into {@code modelsDir} when absent (never overwrites an
     * external file). Returns the number of files extracted.
     *
     * <p>The entries are relative to {@code modelsDir}; resource lookups add the {@code models/}
     * classpath root (see {@link #resourcePath(String)}).</p>
     */
    public static int extractBundled(JavaPlugin plugin, Path modelsDir, List<String> resources)
            throws IOException {
        int extracted = 0;
        for (String resource : resources) {
            Path destination = modelsDir.resolve(resource);
            if (Files.exists(destination)) continue;
            try (var in = Objects.requireNonNull(
                    plugin.getResource(resourcePath(resource)),
                    "Missing bundled resource: " + resource)) {
                Files.createDirectories(destination.getParent());
                Files.copy(in, destination);
                extracted++;
            }
        }
        return extracted;
    }
}