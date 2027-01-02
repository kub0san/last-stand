package dev.laststand.map;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.mvplugins.multiverse.core.MultiverseCoreApi;
import org.mvplugins.multiverse.core.locale.message.Message;
import org.mvplugins.multiverse.core.utils.result.Attempt;
import org.mvplugins.multiverse.core.world.LoadedMultiverseWorld;
import org.mvplugins.multiverse.core.world.MultiverseWorld;
import org.mvplugins.multiverse.core.world.WorldManager;
import org.mvplugins.multiverse.core.world.helpers.WorldFolderResolver;
import org.mvplugins.multiverse.core.world.key.WorldKeyOrName;
import org.mvplugins.multiverse.core.world.options.CreateWorldOptions;
import org.mvplugins.multiverse.core.world.options.ImportWorldOptions;
import org.mvplugins.multiverse.core.world.options.LoadWorldOptions;
import org.mvplugins.multiverse.core.world.options.UnloadWorldOptions;
import org.mvplugins.multiverse.external.vavr.control.Try;

/**
 * Optional Multiverse-Core 5.9 provider. Multiverse owns creation, loading, saving and unloading;
 * this class only selects options and verifies the actual world before exposing it to gameplay.
 * The class is loaded only for an explicit {@code world-provider: multiverse} selection.
 */
public final class MultiverseMapWorldProvider implements MapWorldProvider {
    static final String VOID_BIOME = "@single:minecraft:the_void";
    private final JavaPlugin plugin;
    private final MapCatalog catalog;
    private final String generator;
    private PristineRestore.Transaction restore;

    public MultiverseMapWorldProvider(JavaPlugin plugin, MapCatalog catalog, String generator) {
        if (!MapWorldProviders.OWN_GENERATOR.equals(generator) && !MapWorldProviders.VOIDGEN.equals(generator)) {
            throw new IllegalArgumentException("Unsupported generated-map generator: " + generator);
        }
        this.plugin = plugin;
        this.catalog = catalog;
        this.generator = generator;
    }

    @Override public String name() { return MapWorldProviders.MULTIVERSE; }

    /** Stages the pristine source into the Multiverse folder {@link #ensureWorld} would install into. */
    @Override
    public void stagePristine(MapDefinition def) throws IOException {
        Path expectedFolder = resolveMvFolder(def.worldName());
        if (MapWorldSupport.looksLikeWorld(expectedFolder)) return; // provisionAbsent will import it
        try {
            MapWorldSupport.installFresh(catalog, def, expectedFolder);
        } catch (IOException e) {
            throw new IOException("Failed to install pristine world for map " + def.id() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean worldExists(MapDefinition def) {
        if (Bukkit.getWorld(def.worldName()) != null) return true;
        try {
            WorldManager manager = api().getWorldManager();
            return manager.getLoadedWorld(def.worldName()).isDefined()
                    || manager.getUnloadedWorld(def.worldName()).isDefined();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
    @Override public boolean hasPristine(MapDefinition def) { return MapWorldSupport.hasPristine(catalog, def); }
    @Override public Location resolvePlayerSpawn(MapDefinition def, World world) {
        return MapWorldSupport.resolvePlayerSpawn(def, world);
    }
    @Override public boolean hasSafePlayerSpawn(MapDefinition def, World world) {
        return MapWorldSupport.hasSafePlayerSpawn(def, world);
    }

    @Override
    public boolean isProtected(String name) {
        if (isHardProtected(name)) return true;
        World loaded = Bukkit.getWorld(name);
        if (loaded != null && !MapWorldSupport.hasMarker(actual(loaded))) return true;
        if (!MultiverseCoreApi.isLoaded()) return false;
        try {
            WorldManager manager = api().getWorldManager();
            LoadedMultiverseWorld wrapped = manager.getLoadedWorld(name).getOrNull();
            if (wrapped != null) {
                World world = wrapped.getBukkitWorld().getOrNull();
                if (world == null || !MapWorldSupport.hasMarker(actual(world))) return true;
            }
            MultiverseWorld offline = manager.getUnloadedWorld(name).getOrNull();
            if (offline != null) {
                Path folder = path(offline.getOfflineWorldFolder());
                if (!MapWorldSupport.looksLikeWorld(folder) || !MapWorldSupport.hasMarker(folder)) return true;
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            return true; // cannot prove ownership: never treat as safe to remove
        }
    }

    private boolean isHardProtected(String name) {
        if (name == null) return true;
        String lobby = plugin.getConfig().getString("lobby.world");
        String primary = plugin.getServer() == null || plugin.getServer().getWorlds().isEmpty()
                ? null : plugin.getServer().getWorlds().get(0).getName();
        if (MapWorldSupport.isProtected(name, lobby, primary, null)) return true;
        if (!MultiverseCoreApi.isLoaded()) return false;
        try {
            MultiverseWorld fallback = api().getWorldManager().getDefaultWorld().getOrNull();
            return fallback != null && fallback.getName().equalsIgnoreCase(name);
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * Reuses or imports only an owned world, loads configured managed worlds through Multiverse,
     * or provisions a missing map. No failure path deletes a world folder or overwrites user worlds.
     */
    @Override
    public synchronized World ensureWorld(MapDefinition def) {
        String name = def.worldName();
        if (isHardProtected(name)) {
            throw new IllegalStateException("Refusing to use protected server world '" + name + "'");
        }
        MultiverseCoreApi api = api();
        WorldManager manager = api.getWorldManager();
        World loadedBukkit = Bukkit.getWorld(name);
        LoadedMultiverseWorld managed = manager.getLoadedWorld(name).getOrNull();
        if (loadedBukkit != null) {
            Path live = actual(loadedBukkit);
            requireOwnership(def, live);
            if (managed != null) {
                World wrapped = managed.getBukkitWorld().getOrNull();
                if (wrapped == null || !wrapped.getUID().equals(loadedBukkit.getUID())) {
                    throw new IllegalStateException("Multiverse's loaded world '" + name + "' does not match Bukkit's world instance");
                }
                validateManagedExisting(managed, live);
                persistAutoLoadFalse(manager, managed);
                return prepare(loadedBukkit, def);
            }
            if (manager.getUnloadedWorld(name).isDefined()) {
                throw new IllegalStateException("Multiverse tracks world '" + name + "' as unloaded but Bukkit has it loaded; resolve the conflicting world state before retrying");
            }
            return importLoaded(def, loadedBukkit, api, manager);
        }
        if (managed != null) {
            World wrapped = managed.getBukkitWorld().getOrNull();
            if (wrapped == null) throw new IllegalStateException("Multiverse reports world '" + name + "' loaded without a Bukkit world");
            Path live = actual(wrapped);
            requireOwnership(def, live);
            validateManagedExisting(managed, live);
            persistAutoLoadFalse(manager, managed);
            return prepare(wrapped, def);
        }
        MultiverseWorld offline = manager.getUnloadedWorld(name).getOrNull();
        if (offline != null) return loadManaged(def, api, manager, offline);
        return provisionAbsent(def, api, manager);
    }

    /** An already loaded, unmanaged world may be wrapped only if its existing generator matches its metadata. */
    private World importLoaded(MapDefinition def, World existing, MultiverseCoreApi api, WorldManager manager) {
        Path live = actual(existing);
        boolean generated = generated(live);
        String expected = null;
        if (generated) {
            expected = actualGeneratorId(existing);
            requireActualVoid(existing, expected);
        } else if (existing.getGenerator() != null) {
            throw new IllegalStateException("Prebuilt world '" + def.worldName() + "' is already loaded outside Multiverse with a custom generator; load it through Multiverse or remove the custom generator before enabling this map");
        }
        ImportWorldOptions options = ImportWorldOptions.worldName(def.worldName())
                .environment(World.Environment.NORMAL).useSpawnAdjust(false).doFolderCheck(true);
        if (generated) options.generator(expected).biome(VOID_BIOME);
        Attempt<LoadedMultiverseWorld, ?> result = manager.importWorld(options);
        if (result == null || !result.isSuccess() || result.getOrNull() == null) {
            throw failed("import loaded world '" + def.worldName() + "'", result);
        }
        LoadedMultiverseWorld wrapped = result.getOrNull();
        World world = wrapped.getBukkitWorld().getOrNull();
        if (world == null || !world.getUID().equals(existing.getUID())) {
            throw new IllegalStateException("Multiverse did not adopt the existing Bukkit world '" + def.worldName() + "'");
        }
        if (generated) {
            String saved = requireGeneratedConfig(wrapped);
            if (!saved.equals(expected)) throw inconsistentConfig(def, expected, saved);
            requireActualVoid(world, expected);
        }
        persistAutoLoadFalse(manager, wrapped);
        return prepare(world, def);
    }

    private World loadManaged(MapDefinition def, MultiverseCoreApi api, WorldManager manager, MultiverseWorld offline) {
        String name = def.worldName();
        Path expectedFolder = path(offline.getOfflineWorldFolder());
        if (!MapWorldSupport.looksLikeWorld(expectedFolder)) {
            throw new IllegalStateException("Multiverse world '" + name + "' has no existing world folder at " + expectedFolder + "; refusing to replace it with a fresh world");
        }
        requireOwnership(def, expectedFolder);
        boolean expectedGenerated = generated(expectedFolder);
        String expectedGenerator = expectedGenerated ? requireGeneratedConfig(offline) : null;
        Attempt<LoadedMultiverseWorld, ?> attempt = manager.loadWorld(LoadWorldOptions.world(offline).doFolderCheck(true));
        if (attempt == null || !attempt.isSuccess() || attempt.getOrNull() == null) {
            throw failed("load world '" + name + "'", attempt);
        }
        LoadedMultiverseWorld loaded = attempt.getOrNull();
        try {
            World world = loadedBukkit(loaded, name);
            Path live = actual(world);
            requireOwnership(def, live);
            if (generated(live) != expectedGenerated) {
                throw new IllegalStateException("Multiverse loaded '" + name + "' from a different generation-classified folder: " + live);
            }
            if (expectedGenerated) {
                String saved = requireGeneratedConfig(loaded);
                if (!saved.equals(expectedGenerator)) throw inconsistentConfig(def, expectedGenerator, saved);
                requireActualVoid(world, expectedGenerator);
            }
            persistAutoLoadFalse(manager, loaded);
            return prepare(world, def);
        } catch (RuntimeException | LinkageError e) {
            unloadBestEffort(manager, loaded, false, e);
            throw e;
        }
    }

    /** Last-resort provisioning when no world or pristine source exists. Earlier sources are never overwritten here. */
    private World provisionAbsent(MapDefinition def, MultiverseCoreApi api, WorldManager manager) {
        String name = def.worldName();
        Path expectedFolder = resolveMvFolder(name);
        boolean seeded = false;
        boolean generated = true;
        String expectedGenerator = generator;
        if (MapWorldSupport.looksLikeWorld(expectedFolder)) {
            requireOwnership(def, expectedFolder);
            generated = generated(expectedFolder);
        } else {
            try {
                seeded = MapWorldSupport.installFresh(catalog, def, expectedFolder);
                if (seeded) {
                    // Paper reads the installed folder during Multiverse import. Ownership is
                    // written to the plugin's pristine source copy before that first read.
                    MapWorldSupport.writeMarker(def.id(), expectedFolder);
                    generated = generated(expectedFolder);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to install pristine world for map " + def.id() + ": " + e.getMessage(), e);
            }
        }

        boolean fresh = !seeded && !MapWorldSupport.looksLikeWorld(expectedFolder);
        if (fresh) {
            plugin.getLogger().warning("No prebuilt world found for map " + def.id() + "; creating a generated void world through Multiverse. Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip");
        }
        LoadedMultiverseWorld loaded;
        if (fresh) {
            CreateWorldOptions options = CreateWorldOptions.worldName(name)
                    .environment(World.Environment.NORMAL).worldType(org.bukkit.WorldType.NORMAL)
                    .generator(generator).biome(VOID_BIOME)
                    .generateStructures(false).useSpawnAdjust(false).doFolderCheck(true);
            Attempt<LoadedMultiverseWorld, ?> attempt = manager.createWorld(options);
            if (attempt == null || !attempt.isSuccess() || attempt.getOrNull() == null) {
                throw failed("create void world '" + name + "' with generator " + generator + " (check that multiverse.generator matches an installed enabled generator)", attempt);
            }
            loaded = attempt.getOrNull();
        } else {
            ImportWorldOptions options = ImportWorldOptions.worldName(name)
                    .environment(World.Environment.NORMAL).useSpawnAdjust(false).doFolderCheck(true);
            if (generated) options.generator(generator).biome(VOID_BIOME);
            Attempt<LoadedMultiverseWorld, ?> attempt = manager.importWorld(options);
            if (attempt == null || !attempt.isSuccess() || attempt.getOrNull() == null) {
                throw failed("import owned world '" + name + "'", attempt);
            }
            loaded = attempt.getOrNull();
        }
        try {
            World world = loadedBukkit(loaded, name);
            Path live = actual(world);
            if (!live.equals(expectedFolder)) {
                throw new IllegalStateException("Multiverse placed map world '" + name + "' at " + live + " instead of " + expectedFolder);
            }
            if (!fresh) {
                requireOwnership(def, live);
                if (generated(live) != generated) {
                    throw new IllegalStateException("Multiverse changed the generation classification of '" + name + "' while loading it");
                }
            }
            if (generated) {
                String saved = requireGeneratedConfig(loaded);
                if (!saved.equals(expectedGenerator)) throw inconsistentConfig(def, expectedGenerator, saved);
                requireActualVoid(world, expectedGenerator);
            }
            if (fresh) {
                // Generation metadata first: a partially marked fresh folder must never look
                // prebuilt, even if saving auto-load or building the starter fails and the
                // operator has to retry this map.
                MapWorldSupport.writeGeneration(expectedGenerator, live);
                MapWorldSupport.writeMarker(def.id(), live);
            }
            // Persist auto-load: false before exposing this managed world to the rest of the plugin.
            // Generated worlds already have explicit generator/biome saved by Multiverse above.
            persistAutoLoadFalse(manager, loaded);
            if (fresh) {
                MapStarter.build(world, def);
                plugin.getLogger().info("Built map layout for " + def.id() + " inside " + def.bounds());
            }
            return prepare(world, def);
        } catch (RuntimeException | LinkageError e) {
            unloadBestEffort(manager, loaded, false, e);
            throw e;
        }
    }

    private static World loadedBukkit(LoadedMultiverseWorld loaded, String name) {
        World world = loaded.getBukkitWorld().getOrNull();
        if (world == null || !world.getName().equals(name)) {
            throw new IllegalStateException("Multiverse reported success but did not provide Bukkit world '" + name + "'");
        }
        return world;
    }

    private World prepare(World world, MapDefinition def) {
        MapWorldSupport.lockDown(world);
        MapWorldSupport.applyEnvironment(world, def);
        return world;
    }

    private void validateManagedExisting(MultiverseWorld wrapper, Path live) {
        if (!generated(live)) return;
        String expected = requireGeneratedConfig(wrapper);
        World world = Bukkit.getWorld(wrapper.getName());
        if (world == null) throw new IllegalStateException("Generated map world '" + wrapper.getName() + "' is not loaded in Bukkit");
        requireActualVoid(world, expected);
    }

    /** Saved generator/biome are what Multiverse will apply to the next load; default/blank is not valid for void. */
    private String requireGeneratedConfig(MultiverseWorld wrapper) {
        String saved = wrapper.getGenerator();
        if (!MapWorldProviders.OWN_GENERATOR.equals(saved) && !MapWorldProviders.VOIDGEN.equals(saved)) {
            throw new IllegalStateException("Generated world '" + wrapper.getName() + "' has incompatible Multiverse generator '" + saved
                    + "'. It must be explicitly configured as LastStand or an enabled VoidGen; refusing to load it with vanilla generation.");
        }
        requireGeneratorAvailable(saved, wrapper.getName());
        if (!VOID_BIOME.equals(wrapper.getBiome())) {
            throw new IllegalStateException("Generated world '" + wrapper.getName() + "' has incompatible Multiverse biome '" + wrapper.getBiome()
                    + "'; expected explicit '" + VOID_BIOME + "' so reloads keep THE_VOID.");
        }
        if (wrapper.getEnvironment() != World.Environment.NORMAL) {
            throw new IllegalStateException("Generated world '" + wrapper.getName() + "' has Multiverse environment " + wrapper.getEnvironment()
                    + "; generated LastStand maps use NORMAL with a bound void generator. Use world-provider: paper for native NORMAL worlds.");
        }
        return saved;
    }

    private void requireGeneratorAvailable(String id, String name) {
        if (MapWorldProviders.VOIDGEN.equals(id) && !Bukkit.getPluginManager().isPluginEnabled(MapWorldProviders.VOIDGEN)) {
            throw new IllegalStateException("Generated world '" + name + "' is configured for VoidGen, but the optional VoidGen plugin is not enabled; install/enable it or choose LastStand");
        }
    }

    /** Verifies the real loaded generator (not just the saved string) and samples the real biome provider. */
    private void requireActualVoid(World world, String expected) {
        requireGeneratorAvailable(expected, world.getName());
        if (world.getEnvironment() != World.Environment.NORMAL) {
            throw new IllegalStateException("Generated map world '" + world.getName() + "' loaded with environment " + world.getEnvironment() + " instead of NORMAL");
        }
        ChunkGenerator chunkGenerator = world.getGenerator();
        boolean generatorMatches = MapWorldProviders.OWN_GENERATOR.equals(expected)
                ? chunkGenerator instanceof VoidGenerator
                : chunkGenerator != null && chunkGenerator.getClass().getName().startsWith("de.xtkq.voidgen.");
        if (!generatorMatches) {
            throw new IllegalStateException("Map world '" + world.getName() + "' loaded with generator "
                    + (chunkGenerator == null ? "default vanilla" : chunkGenerator.getClass().getName())
                    + " instead of " + expected + "; refusing to expose a world that generates natural terrain");
        }
        BiomeProvider biomes = world.getBiomeProvider();
        if (biomes == null) {
            throw new IllegalStateException("Generated map world '" + world.getName() + "' loaded without a biome provider");
        }
        int[] xs = {0, 16, -48, 256};
        int[] zs = {0, -32, 80, -224};
        int[] ys = {world.getMinHeight(), 0, Math.min(world.getMaxHeight() - 1, 64)};
        for (int x : xs) {
            for (int z : zs) {
                for (int y : ys) {
                    Biome biome = biomes.getBiome(world, x, y, z);
                    if (biome != Biome.THE_VOID) {
                        throw new IllegalStateException("Generated map world '" + world.getName() + "' reports biome " + biome
                                + " at " + x + "/" + y + "/" + z + " instead of THE_VOID");
                    }
                }
            }
        }
        List<Biome> all = biomes.getBiomes(world);
        if (all == null || all.isEmpty() || all.stream().anyMatch(b -> b != Biome.THE_VOID)) {
            throw new IllegalStateException("Generated map world '" + world.getName() + "' has a biome provider that is not void-only");
        }
    }

    /** Identifies an already loaded generated world's actual generator so an import can preserve it. */
    private String actualGeneratorId(World world) {
        ChunkGenerator actual = world.getGenerator();
        if (actual instanceof VoidGenerator) return MapWorldProviders.OWN_GENERATOR;
        if (actual != null && actual.getClass().getName().startsWith("de.xtkq.voidgen.")) {
            return MapWorldProviders.VOIDGEN;
        }
        throw new IllegalStateException("Generated map world '" + world.getName() + "' is loaded with unsupported generator "
                + (actual == null ? "default vanilla" : actual.getClass().getName()) + "; refusing to wrap it");
    }

    private static void requireOwnership(MapDefinition def, Path folder) {
        MapWorldSupport.requireOwnership(def.worldName(), def.id(), folder);
    }

    /** Distinguishes an old/prebuilt world with no marker from malformed generated metadata. */
    private static boolean generated(Path folder) {
        if (!MapWorldSupport.hasGenerationMetadata(folder)) return false;
        if (!MapWorldSupport.isLastStandGenerated(folder)) {
            throw new IllegalStateException("World folder " + folder + " has malformed " + MapWorldSupport.GENERATION_MARKER
                    + " metadata; repair or remove the marker manually before loading it");
        }
        return true;
    }

    private static IllegalStateException inconsistentConfig(MapDefinition def, String expected, String actual) {
        return new IllegalStateException("Multiverse saved generator '" + actual + "' for map " + def.id()
                + " instead of '" + expected + "'; refusing to continue with inconsistent world configuration");
    }

    private void persistAutoLoadFalse(WorldManager manager, MultiverseWorld loaded) {
        Try<Void> setting = loaded.setAutoLoad(false);
        if (setting == null || setting.isFailure()) {
            throw new IllegalStateException("Could not disable Multiverse auto-load for '" + loaded.getName() + "': " + failure(setting == null ? null : setting.getCause()));
        }
        Try<Void> saving = manager.saveWorldsConfig();
        if (saving == null || saving.isFailure()) {
            // auto-load=false was applied to the loaded world in memory; an unwritable
            // worlds.yml must not block activation of a usable map (#194). Ownership markers
            // remain the primary guard.
            plugin.getLogger().warning("Could not persist Multiverse worlds.yml after disabling auto-load for '"
                    + loaded.getName() + "': " + failure(saving == null ? null : saving.getCause())
                    + "; continuing (auto-load=false may not survive a restart)");
        }
        if (loaded.isAutoLoad()) throw new IllegalStateException("Multiverse did not apply auto-load: false to '" + loaded.getName() + "'");
    }

    /** Controlled cleanup for a world this call just loaded/created; never deletes files or unloads pre-existing worlds. */
    private void unloadBestEffort(WorldManager manager, LoadedMultiverseWorld loaded, boolean save, Throwable primary) {
        try {
            Attempt<MultiverseWorld, ?> result = manager.unloadWorld(UnloadWorldOptions.world(loaded)
                    .unloadBukkitWorld(true).saveBukkitWorld(save));
            if (result == null || !result.isSuccess()) {
                plugin.getLogger().severe("Could not unload newly loaded world '" + loaded.getName() + "' after failure: " + failure(result));
            } else if (Bukkit.getWorld(loaded.getName()) != null) {
                plugin.getLogger().severe("Multiverse reported unloading '" + loaded.getName() + "' but Bukkit still has it loaded");
            }
        } catch (RuntimeException | LinkageError cleanupError) {
            primary.addSuppressed(cleanupError);
            plugin.getLogger().severe("Could not unload newly loaded world '" + loaded.getName() + "' after failure: " + cleanupError.getMessage());
        }
    }

    private static MultiverseCoreApi api() {
        if (!MultiverseCoreApi.isLoaded()) {
            throw new IllegalStateException("world-provider: multiverse requires a loaded Multiverse-Core 5.9.0 API; check plugin order/startup logs or set world-provider: paper");
        }
        MultiverseCoreApi api = MultiverseCoreApi.get();
        if (api == null) throw new IllegalStateException("Multiverse-Core reports loaded but its API is unavailable");
        return api;
    }

    private static Path resolveMvFolder(String name) {
        Attempt<WorldKeyOrName, ?> parsed = WorldKeyOrName.parse(name);
        if (parsed == null || !parsed.isSuccess() || parsed.getOrNull() == null) {
            throw failed("parse world name '" + name + "'", parsed);
        }
        File folder = WorldFolderResolver.resolve(parsed.getOrNull());
        if (folder == null) throw new IllegalStateException("Multiverse did not resolve a folder for world '" + name + "'");
        return path(folder);
    }

    private static Path actual(World world) {
        return world.getWorldFolder().toPath().toAbsolutePath().normalize();
    }

    private static Path path(File folder) {
        if (folder == null) throw new IllegalStateException("World folder is unavailable");
        return folder.toPath().toAbsolutePath().normalize();
    }

    private static IllegalStateException failed(String action, Attempt<?, ?> attempt) {
        if (attempt == null) return new IllegalStateException("Multiverse could not " + action + ": no result");
        return new IllegalStateException("Multiverse could not " + action + ": " + failure(attempt));
    }

    private static String failure(Attempt<?, ?> attempt) {
        if (attempt == null) return "no result";
        try {
            Message message = attempt.getFailureMessage();
            if (message != null) {
                String text = message.rawFormatted();
                if (text != null && !text.isBlank()) return text;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Fall back to the stable enum reason if a localized message cannot be rendered.
        }
        return String.valueOf(attempt.getFailureReason());
    }

    private static String failure(Throwable error) {
        if (error == null) return "unknown error";
        return error.getMessage() == null || error.getMessage().isBlank() ? error.getClass().getSimpleName() : error.getMessage();
    }

    /** Unloads only through Multiverse and checks that Bukkit really unloaded the world. */
    @Override
    public synchronized void unloadWorld(World world, boolean save) {
        if (world == null) return;
        String name = world.getName();
        if (isHardProtected(name)) throw new IllegalStateException("Refusing to unload protected server world '" + name + "'");
        if (!MapWorldSupport.hasMarker(actual(world))) throw new IllegalStateException("Refusing to unload unowned world '" + name + "'");
        WorldManager manager = api().getWorldManager();
        LoadedMultiverseWorld managed = manager.getLoadedWorld(world).getOrNull();
        if (managed == null) {
            throw new IllegalStateException("World '" + name + "' is not loaded through Multiverse; refusing to bypass its lifecycle");
        }
        World wrapped = managed.getBukkitWorld().getOrNull();
        if (wrapped == null || !wrapped.getUID().equals(world.getUID())) {
            throw new IllegalStateException("Multiverse's loaded world '" + name + "' does not match the Bukkit world being unloaded");
        }
        Attempt<MultiverseWorld, ?> result = manager.unloadWorld(UnloadWorldOptions.world(managed)
                .unloadBukkitWorld(true).saveBukkitWorld(save));
        if (result == null || !result.isSuccess()) throw failed("unload world '" + name + "'", result);
        if (Bukkit.getWorld(name) != null) {
            throw new IllegalStateException("Multiverse reported unloading '" + name + "' but Bukkit still has it loaded");
        }
    }

    private record RestorePlan(Path live) {}

    /**
     * Validates Multiverse's persisted generator/biome before touching disk. Generated and prebuilt
     * source generations are not silently mixed: the reload config must explicitly match the restored kind.
     */
    @Override
    public synchronized void restoreFromPristine(MapDefinition def) throws IOException {
        RestorePlan plan;
        try {
            MultiverseCoreApi api = api();
            WorldManager manager = api.getWorldManager();
            if (Bukkit.getWorld(def.worldName()) != null || manager.getLoadedWorld(def.worldName()).isDefined()) {
                throw new PristineRestore.RestoreRefusedException("World '" + def.worldName() + "' must be unloaded through Multiverse before pristine restoration");
            }
            MultiverseWorld wrapper = manager.getUnloadedWorld(def.worldName()).getOrNull();
            if (wrapper == null) throw new PristineRestore.RestoreRefusedException("Multiverse no longer manages map world '" + def.worldName() + "'; nothing to restore");
            Path live = path(wrapper.getOfflineWorldFolder());
            if (!MapWorldSupport.looksLikeWorld(live)) {
                throw new PristineRestore.RestoreRefusedException("Multiverse world '" + def.worldName() + "' has no existing world folder at " + live);
            }
            requireOwnership(def, live);
            boolean existingGenerated = generated(live);
            boolean sourceGenerated = MapWorldSupport.pristineIsGenerated(catalog, def);
            if (existingGenerated && !sourceGenerated) {
                throw new PristineRestore.RestoreRefusedException("Cannot restore a prebuilt pristine source into generated Multiverse world '" + def.worldName()
                        + "' because its saved void generator would be applied to the restored world. Use a generated pristine snapshot, or resolve this incompatible replacement manually.");
            }
            if (existingGenerated || sourceGenerated) {
                // For a prebuilt wrapper this only succeeds when it was explicitly configured
                // with a safe void generator/biome already; this adapter never edits those fields.
                requireGeneratedConfig(wrapper);
            }
            plan = new RestorePlan(live);
        } catch (PristineRestore.RestoreRefusedException e) {
            restore = null;
            throw e;
        } catch (RuntimeException | LinkageError e) {
            restore = null;
            throw new PristineRestore.RestoreRefusedException("Cannot restore Multiverse world '" + def.worldName() + "': " + failure(e));
        } catch (IOException e) {
            restore = null;
            throw new PristineRestore.RestoreRefusedException("Cannot inspect pristine source for '" + def.worldName() + "': " + failure(e));
        }
        try {
            restore = MapWorldSupport.restore(catalog, def, plan.live());
        } catch (PristineRestore.RestoreRefusedException e) {
            restore = null;
            throw e;
        } catch (IOException e) {
            restore = null;
            throw e;
        }
    }

    @Override
    public synchronized void commitRestore(MapDefinition def) {
        PristineRestore.Transaction tx = restore;
        if (tx == null) return;
        MapWorldSupport.commit(tx, plugin.getLogger(), def);
        restore = null;
    }

    @Override
    public synchronized void rollbackRestore(MapDefinition def) throws IOException {
        PristineRestore.Transaction tx = restore;
        if (tx == null) return;
        MapWorldSupport.rollback(tx, plugin.getLogger());
        restore = null; // only clear on success
    }
}
