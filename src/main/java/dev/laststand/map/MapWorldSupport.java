package dev.laststand.map;

import dev.laststand.map.MapDefinition.SpawnSurface;
import dev.laststand.core.BlockPos;
import dev.laststand.core.SpawnAnimation;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Biome;

/**
 * Shared map-world rules: ownership markers, Paper dimension-folder placement, safe spawns,
 * gameplay lockdown, the bounded starter layout and staged pristine file replacement.
 * These helpers never decide whether an external world manager should unload or create a world;
 * loaded worlds always use their reported folder and provider-owned world operations.
 */
public final class MapWorldSupport {
    public static final String MARKER = "laststand-map.id";
    /** Written only for worlds generated as void maps (not prebuilt imports); value is the plugin generator name. */
    static final String GENERATION_MARKER = "laststand-map.generator";
    static final Set<String> SERVER_WORLDS = Set.of("world", "world_nether", "world_the_end");
    private static final Set<String> PAPER_DIMENSIONS = SERVER_WORLDS;

    private MapWorldSupport() {}

    /** The folder Paper uses for an API-created world: the primary level's dimension storage when available. */
    static Path worldFolder(Path levelDirectory, Path container, String worldName) {
        if (levelDirectory != null) {
            return levelDirectory.resolve("dimensions").resolve("minecraft").resolve(worldName);
        }
        return container.resolve(worldName);
    }

    /** Existing current-layout folder, a legacy server-root folder, or the preferred new folder. */
    static Path resolveFolder(World loaded, Path levelDirectory, Path container, String worldName) {
        if (loaded != null) return loaded.getWorldFolder().toPath().toAbsolutePath().normalize();
        Path preferred = worldFolder(levelDirectory, container, worldName).toAbsolutePath().normalize();
        if (looksLikeWorld(preferred)) return preferred;
        Path legacy = container.resolve(worldName).toAbsolutePath().normalize();
        if (looksLikeWorld(legacy)) return legacy;
        return Files.exists(preferred) ? preferred : legacy;
    }

    static boolean looksLikeWorld(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return false;
        return Files.isRegularFile(dir.resolve("level.dat"))
                || Files.isDirectory(dir.resolve("region"))
                || Files.isRegularFile(dir.resolve("paper-world.yml"));
    }

    /** The existing world folder for a world name (loaded or on disk), or null when none exists. */
    public static Path worldFolderOnDisk(String worldName) {
        if (worldName == null || worldName.isBlank()) return null;
        World loaded = Bukkit.getWorld(worldName);
        Path folder = resolveFolder(loaded, levelDirectory(), container(), worldName);
        return looksLikeWorld(folder) ? folder : null;
    }

    /** Deletes a world folder and everything inside it. */
    public static void deleteFolder(Path folder) throws IOException {
        if (folder == null || !Files.exists(folder)) return;
        List<Path> all;
        try (var paths = Files.walk(folder)) {
            all = paths.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path p : all) Files.delete(p);
    }

    static boolean isProtected(String name, String lobbyName, String primaryName, World loaded) {
        if (name == null) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        if (SERVER_WORLDS.contains(lower)) return true;
        if (primaryName != null && primaryName.equalsIgnoreCase(name)) return true;
        if (lobbyName != null && lobbyName.equalsIgnoreCase(name)) return true;
        return loaded != null && !hasMarker(loaded.getWorldFolder().toPath());
    }

    static boolean hasMarker(Path folder) {
        if (folder == null) return false;
        try {
            return MapIds.isValid(Files.readString(folder.resolve(MARKER)).trim());
        } catch (IOException e) {
            return false;
        }
    }

    static void requireOwnership(String worldName, String mapId, Path folder) {
        Path marker = folder.resolve(MARKER);
        if (!Files.isRegularFile(marker)) {
            throw new IllegalStateException("World '" + worldName + "' has no " + MARKER
                    + " marker; refusing to claim an unowned world");
        }
        try {
            String owner = Files.readString(marker).trim();
            if (!owner.equals(mapId)) {
                throw new IllegalStateException("World '" + worldName + "' is owned by map '" + owner
                        + "', not '" + mapId + "'");
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read world ownership marker: " + e.getMessage(), e);
        }
    }

    static void writeMarker(String mapId, Path folder) {
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(MARKER), MapIds.requireValid(mapId));
        } catch (IOException e) {
            throw new IllegalStateException("Could not write world ownership marker for " + mapId
                    + ": " + e.getMessage(), e);
        }
    }

    static void writeGeneration(String generator, Path folder) {
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(GENERATION_MARKER), generator);
        } catch (IOException e) {
            throw new IllegalStateException("Could not write world generation metadata: " + e.getMessage(), e);
        }
    }

    static boolean isLastStandGenerated(Path folder) {
        try {
            Path marker = folder.resolve(GENERATION_MARKER);
            return Files.isRegularFile(marker) && !Files.readString(marker).isBlank();
        } catch (IOException e) {
            return false;
        }
    }

    /** Presence check used to fail closed on malformed generation metadata instead of treating it as prebuilt. */
    static boolean hasGenerationMetadata(Path folder) {
        return folder != null && Files.exists(folder.resolve(GENERATION_MARKER));
    }

    /**
     * Whether the pristine source that installFresh() would choose is marked as a void-generated
     * world. Used before a filesystem restore so an external provider can check its saved generator.
     */
    static boolean pristineIsGenerated(MapCatalog catalog, MapDefinition def) throws IOException {
        Path mapDir = catalog.mapDir(def.id()).toPath();
        Path worldDir = mapDir.resolve("world");
        if (looksLikeWorld(worldDir)) return sourceGenerated(worldDir);
        Path zip = mapDir.resolve("pristine.zip");
        if (!Files.isRegularFile(zip)) return false;
        try (var fs = FileSystems.newFileSystem(zip, (ClassLoader) null)) {
            Path root = fs.getPath("/");
            Path sourceRoot = root;
            try (var top = Files.list(root)) {
                var entries = top.filter(p -> !p.getFileName().toString().isBlank()).toList();
                if (entries.size() == 1 && Files.isDirectory(entries.get(0))) sourceRoot = entries.get(0);
            }
            return sourceGenerated(sourceRoot);
        }
    }

    private static boolean sourceGenerated(Path source) throws IOException {
        if (!hasGenerationMetadata(source)) return false;
        if (!isLastStandGenerated(source)) {
            throw new IOException("Pristine source " + source + " has empty or malformed " + GENERATION_MARKER
                    + " metadata; repair the source before restoring");
        }
        return true;
    }

    static Location resolvePlayerSpawn(MapDefinition def, World world) {
        return resolvePlayerSpawns(def, world).get(0);
    }

    static List<Location> resolvePlayerSpawns(MapDefinition def, World world) {
        SpawnSurface surface = def.playerSurface();
        List<Location> out = new ArrayList<>();
        for (MapDefinition.PlayerSpawn spawn : def.playerSpawns()) {
            BlockPos p = spawn.at();
            int y = surfaceY(world, p.x(), p.z(), p.y(), surface.maxDrop(), surface.maxRise(), surface.headroom());
            if (y == Integer.MIN_VALUE) {
                throw new IllegalStateException("No safe player spawn surface for map " + def.id() + " near " + p);
            }
            out.add(new Location(world, p.x() + 0.5, y, p.z() + 0.5, spawn.yaw(), spawn.pitch()));
        }
        return out;
    }

    static boolean hasSafePlayerSpawn(MapDefinition def, World world) {
        SpawnSurface surface = def.playerSurface();
        for (MapDefinition.PlayerSpawn spawn : def.playerSpawns()) {
            BlockPos p = spawn.at();
            if (surfaceY(world, p.x(), p.z(), p.y(), surface.maxDrop(), surface.maxRise(), surface.headroom())
                    == Integer.MIN_VALUE) {
                return false;
            }
        }
        return true;
    }

    /** Single surface-resolution rule shared by map validation, player spawns and zombie spawns. */
    public static int surfaceY(World world, int x, int z, int startY, int maxDrop, int maxRise, int headroom) {
        java.util.function.IntPredicate solid = yy -> {
            Block b = world.getBlockAt(x, yy, z);
            return b.getType().isSolid() && !b.isLiquid();
        };
        java.util.function.IntPredicate clear = yy -> {
            Block b = world.getBlockAt(x, yy, z);
            return b.isPassable() && !b.isLiquid();
        };
        return SpawnAnimation.ground(startY, Math.max(0, maxDrop), Math.max(0, maxRise), Math.max(1, headroom), solid, clear);
    }

    /** The map-world rules. Callers decide whether a world is eligible; server worlds are never altered. */
    static void lockDown(World world) {
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        world.setGameRule(GameRules.FALL_DAMAGE, false);
        world.setGameRule(GameRules.MOB_GRIEFING, true);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
        world.setGameRule(GameRules.RAIDS, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
        world.setGameRule(GameRules.BLOCK_DROPS, false);
        world.setDifficulty(Difficulty.NORMAL);
        world.setKeepSpawnInMemory(false);
    }

    static void applyEnvironment(World world, MapDefinition def) {
        MapEnvironment env = def.environment();
        switch (env.weather()) {
            case RAIN -> { world.setStorm(true); world.setThundering(false); }
            case THUNDER -> { world.setStorm(true); world.setThundering(true); }
            case CLEAR -> { world.setStorm(false); world.setThundering(false); }
        }
        world.setTime(dev.laststand.core.SkyTime.offset(dev.laststand.core.SkyTime.DAY, env.timeOffset()));
    }

    /** Writes pristine source into a new map folder; returns false when no source is available. */
    static boolean installFresh(MapCatalog catalog, MapDefinition def, Path destination) throws IOException {
        Path mapDir = catalog.mapDir(def.id()).toPath();
        Path worldDir = mapDir.resolve("world");
        Path zip = mapDir.resolve("pristine.zip");
        if (looksLikeWorld(worldDir)) {
            PristineRestore.copyTree(worldDir, destination);
            return true;
        }
        if (Files.isRegularFile(zip)) {
            unzip(zip, destination);
            return true;
        }
        return false;
    }

    static boolean hasPristine(MapCatalog catalog, MapDefinition def) {
        Path dir = catalog.mapDir(def.id()).toPath();
        return looksLikeWorld(dir.resolve("world")) || Files.isRegularFile(dir.resolve("pristine.zip"));
    }

    /** Marker is part of a pristine stage too, so every restore carries the ownership proof. */
    static PristineRestore.Transaction restore(MapCatalog catalog, MapDefinition def) throws IOException {
        return restore(catalog, def, resolveFolder(Bukkit.getWorld(def.worldName()), levelDirectory(), container(), def.worldName()));
    }

    /** Transaction at an explicit live folder, e.g. the destination supplied by a world-manager plugin. */
    static PristineRestore.Transaction restore(MapCatalog catalog, MapDefinition def, Path live) throws IOException {
        if (!hasPristine(catalog, def)) {
            throw new IOException("No pristine world source found (maps/" + def.id() + "/world or pristine.zip)");
        }
        live = live.toAbsolutePath().normalize();
        // A managed generated world stays generated when its terrain is restored. Older pristine
        // snapshots may only contain terrain, not this plugin's ownership/generation metadata.
        boolean keepGenerated = isLastStandGenerated(live);
        PristineRestore transaction = new PristineRestore();
        try {
            transaction.restore(live, restoreSibling(live, "restore_tmp"), restoreSibling(live, "restore_bak"), stage -> {
                if (!installFresh(catalog, def, stage)) throw new IOException("No pristine world source found for " + def.id());
                transaction.markerTarget(stage);
                writeMarker(def.id(), stage);
                if (keepGenerated && !isLastStandGenerated(stage)) writeGeneration("LastStand", stage);
            });
        } catch (PristineRestore.RestoreRefusedException e) {
            throw e; // nothing on disk changed: there is no in-flight transaction
        }
        return new PristineRestore.Transaction(transaction, live, restoreSibling(live, "restore_bak"));
    }

    static void commit(PristineRestore.Transaction tx, java.util.logging.Logger logger, MapDefinition def) {
        if (tx == null) return;
        try {
            tx.restore().commit(tx.backup());
        } catch (IOException e) {
            logger.warning("Regenerated " + def.id()
                    + " but could not delete its restore backup; remove " + tx.backup() + " manually: " + e.getMessage());
        }
    }

    static void rollback(PristineRestore.Transaction tx, java.util.logging.Logger logger) throws IOException {
        if (tx == null) return;
        try {
            tx.restore().rollback(tx.live(), tx.backup());
        } catch (IOException e) {
            logger.severe("Restore rollback failed (backup kept for retry): " + e.getMessage());
            throw e;
        }
    }

    private static Path restoreSibling(Path live, String suffix) {
        return live.resolveSibling(live.getFileName() + "." + suffix);
    }

    static Path levelDirectory() {
        return Bukkit.getServer() == null ? null : Bukkit.getServer().getLevelDirectory();
    }

    static Path container() {
        return Bukkit.getWorldContainer().toPath();
    }

    static void unzip(Path zip, Path dst) throws IOException {
        Files.createDirectories(dst);
        Path normalizedDst = dst.toAbsolutePath().normalize();
        try (var fs = FileSystems.newFileSystem(zip, (ClassLoader) null)) {
            Path root = fs.getPath("/");
            Path sourceRoot = root;
            try (var top = Files.list(root)) {
                var entries = top.filter(p -> !p.getFileName().toString().isBlank()).toList();
                if (entries.size() == 1 && Files.isDirectory(entries.get(0))) sourceRoot = entries.get(0);
            }
            final Path srcRoot = sourceRoot;
            try (var walk = Files.walk(srcRoot)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    String rel = srcRoot.relativize(p).toString().replace('\\', '/');
                    if (rel.isBlank()) continue;
                    Path target = normalizedDst.resolve(rel).normalize();
                    if (!target.startsWith(normalizedDst)) {
                        throw new IOException("Zip entry escapes destination: " + rel);
                    }
                    if (Files.isDirectory(p)) Files.createDirectories(target);
                    else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }
}
