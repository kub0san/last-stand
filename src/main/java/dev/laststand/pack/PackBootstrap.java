package dev.laststand.pack;

import dev.laststand.LastStandPlugin;
import dev.laststand.model.ModelManager;
import dev.laststand.model.ModelRegistry;
import dev.laststand.model.bettermodel.BetterModelBootstrap;
import dev.laststand.model.bettermodel.BetterModelProvider;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Builds the resource pack at startup from the bundled static ZIP plus BetterModel's generated pack.
 *
 * <p>The static pack is the baseline; BetterModel assets are added best-effort. A missing/unreadable
 * static pack or a failed build disables distribution but never aborts plugin enable. The model
 * manager is available only when the merged artifact was built.</p>
 *
 * <p>Reworked from shenanigans-core's {@code ResourcePackBootstrap}
 * (kub0san/shenanigans-core, GPL-3.0).</p>
 */
public final class PackBootstrap {

    private static final String STATIC_PACK = "laststand-resource-pack.zip";

    private PackBootstrap() {
    }

    /** The finished artifact and the model manager; never throws. */
    public record Result(PackArtifact artifact, ModelManager modelManager) {
    }

    /** Builds the artifact and model manager. Never throws; returns a result with null artifact on failure. */
    public static Result init(LastStandPlugin plugin) {
        ModelRegistry registry = new ModelRegistry();
        Optional<Path> packDirectory = Optional.empty();
        try {
            BetterModelBootstrap.LoadResult load = BetterModelBootstrap.safeReloadAndLoad(plugin);
            registry = load.registry();
            packDirectory = load.packDirectory();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING,
                    "[model] BetterModel initialization failed; using the static pack", e);
        }

        List<PackSource> sources = new ArrayList<>();
        try (InputStream in = plugin.getResource(STATIC_PACK)) {
            if (in == null) {
                throw new IllegalStateException("Bundled resource pack missing from the jar: " + STATIC_PACK);
            }
            sources.add(PackSource.fromZip("static", in));
            packDirectory.ifPresent(path -> addBetterModelSource(sources, path, plugin));
            return build(sources, registry, plugin.getLogger());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not build the resource pack; custom pack disabled", e);
            return new Result(null, unavailableManager(registry));
        }
    }

    static Result build(List<PackSource> sources, ModelRegistry registry, Logger logger) {
        try {
            PackArtifact artifact = PackBuilder.build(sources);
            return new Result(artifact,
                    new ModelManager(registry, new BetterModelProvider(registry), true));
        } catch (RuntimeException e) {
            logger.log(Level.SEVERE, "Could not build the merged resource pack; custom pack disabled", e);
            return new Result(null, unavailableManager(registry));
        }
    }

    private static ModelManager unavailableManager(ModelRegistry registry) {
        return new ModelManager(registry, new BetterModelProvider(registry), false);
    }

    private static void addBetterModelSource(List<PackSource> sources, Path path, LastStandPlugin plugin) {
        try {
            // BetterModel's pack type (zip|folder) decides whether the generated pack is a file or
            // a directory; accept both so model assets are never silently dropped.
            PackSource source = Files.isDirectory(path)
                    ? PackSource.fromDirectory("bettermodel", path)
                    : PackSource.fromZip("bettermodel",
                            Files.newInputStream(path));
            sources.add(source);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not read BetterModel generated pack; using static pack only", e);
        }
    }
}
