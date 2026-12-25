package dev.laststand.map;

import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.SpawnAnimation;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

/** Loads/unloads dedicated map worlds and binds the Arena facade. */
public final class MapWorldManager {
    private final JavaPlugin plugin;
    private final File mapsDir;

    public MapWorldManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mapsDir = new File(plugin.getDataFolder(), "maps");
    }

    public File mapsDir() { return mapsDir; }

    public File mapDir(String id) { return new File(mapsDir, MapIds.requireValid(id)); }

    public MapDefinition loadDefinition(String id) {
        File file = new File(mapDir(id), "map.yml");
        if (!file.isFile()) throw new IllegalStateException("Map config not found: " + file);
        return MapDefinition.load(file);
    }

    /** Ensures the world for this map is loaded. Extracts/copies pristine source if needed. */
    public World ensureWorld(MapDefinition def) {
        String name = def.worldName();
        if (Bukkit.getWorlds() != null && !Bukkit.getWorlds().isEmpty() && Bukkit.getWorlds().get(0).getName().equalsIgnoreCase(name)) {
            throw new IllegalStateException("Refusing to use primary server world '" + name + "'");
        }
        World existing = Bukkit.getWorld(name);
        if (existing != null) {
            requireOwnership(def, new File(Bukkit.getWorldContainer(), name));
            lockDown(existing);
            return existing;
        }

        File worldFolder = new File(Bukkit.getWorldContainer(), name);
        File levelDat = new File(worldFolder, "level.dat");
        if (!levelDat.isFile()) {
            installPristine(def, worldFolder);
        }
        WorldCreator creator = new WorldCreator(name).keepSpawnLoaded(TriState.FALSE);
        if (!new File(worldFolder, "level.dat").isFile()) {
            plugin.getLogger().warning("No prebuilt world found for map " + def.id() + "; creating an empty void world. Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip");
            creator.environment(World.Environment.NORMAL).generator(new VoidGenerator());
        }
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("Could not load world " + name);
        writeOwnershipMarker(def, new File(Bukkit.getWorldContainer(), name));
        lockDown(world);
        return world;
    }

    private void requireOwnership(MapDefinition def, File worldFolder) {
        File marker = new File(worldFolder, "laststand-map.id");
        if (marker.isFile()) {
            try {
                String owner = Files.readString(marker.toPath()).trim();
                if (!owner.equals(def.id())) {
                    throw new IllegalStateException("World '" + def.worldName() + "' is owned by map '" + owner + "', not '" + def.id() + "'");
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read world ownership marker: " + e.getMessage(), e);
            }
            return;
        }
        // No marker yet: allow only dedicated naming convention, then stamp marker.
        if (!def.worldName().equalsIgnoreCase("laststand_" + def.id())) {
            throw new IllegalStateException("World '" + def.worldName() + "' has no LastStand ownership marker; refusing to claim it");
        }
        writeOwnershipMarker(def, worldFolder);
    }

    private void writeOwnershipMarker(MapDefinition def, File worldFolder) {
        try {
            Files.createDirectories(worldFolder.toPath());
            Files.writeString(new File(worldFolder, "laststand-map.id").toPath(), def.id());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write world ownership marker for " + def.id() + ": " + e.getMessage());
        }
    }

    public boolean hasPristine(MapDefinition def) {
        File dir = mapDir(def.id());
        return new File(dir, "world/level.dat").isFile() || new File(dir, "pristine.zip").isFile();
    }

    private void installPristine(MapDefinition def, File worldFolder) {
        File dir = mapDir(def.id());
        File worldDir = new File(dir, "world");
        File pristineZip = new File(dir, "pristine.zip");
        try {
            if (new File(worldDir, "level.dat").isFile()) {
                copyTree(worldDir.toPath(), worldFolder.toPath());
                plugin.getLogger().info("Installed pristine world folder for map " + def.id());
            } else if (pristineZip.isFile()) {
                unzip(pristineZip.toPath(), worldFolder.toPath());
                plugin.getLogger().info("Extracted pristine.zip for map " + def.id());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to install pristine world for " + def.id() + ": " + e.getMessage(), e);
        }
    }

    public void restoreFromPristine(MapDefinition def) throws IOException {
        File dir = mapDir(def.id());
        File worldDir = new File(dir, "world");
        File pristineZip = new File(dir, "pristine.zip");
        if (!new File(worldDir, "level.dat").isFile() && !pristineZip.isFile()) {
            throw new IOException("No pristine world source found (maps/" + def.id() + "/world or pristine.zip)");
        }
        File container = Bukkit.getWorldContainer();
        File worldFolder = new File(container, def.worldName());
        File staging = new File(container, def.worldName() + ".restore_tmp");
        File backup = new File(container, def.worldName() + ".restore_bak");
        deleteTree(staging.toPath());
        deleteTree(backup.toPath());
        try {
            if (new File(worldDir, "level.dat").isFile()) {
                copyTree(worldDir.toPath(), staging.toPath());
            } else {
                unzip(pristineZip.toPath(), staging.toPath());
            }
            if (!new File(staging, "level.dat").isFile()) {
                throw new IOException("Staged restore is missing level.dat");
            }
            if (worldFolder.exists() && !worldFolder.renameTo(backup)) {
                // fallback: copy+delete
                copyTree(worldFolder.toPath(), backup.toPath());
                deleteTree(worldFolder.toPath());
            }
            try {
                Files.move(staging.toPath(), worldFolder.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException moveErr) {
                copyTree(staging.toPath(), worldFolder.toPath());
                deleteTree(staging.toPath());
            }
            deleteTree(backup.toPath());
            writeOwnershipMarker(def, worldFolder);
        } catch (Exception e) {
            // rollback
            try {
                if (!new File(worldFolder, "level.dat").isFile() && new File(backup, "level.dat").isFile()) {
                    deleteTree(worldFolder.toPath());
                    Files.move(backup.toPath(), worldFolder.toPath(), StandardCopyOption.ATOMIC_MOVE);
                }
            } catch (Exception ignored) {}
            deleteTree(staging.toPath());
            if (e instanceof IOException io) throw io;
            throw new IOException("Restore failed: " + e.getMessage(), e);
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (var walk = Files.walk(path)) {
            for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    public void unloadWorld(String worldName, boolean save) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;
        if (world.equals(Bukkit.getWorlds().get(0))) return;
        boolean ok = Bukkit.unloadWorld(world, save);
        if (!ok) throw new IllegalStateException("Could not unload world " + worldName);
    }

    /** Derive a safe player spawn on the surface near the configured point. */
    public Location resolvePlayerSpawn(MapDefinition def, World world) {
        BlockPos p = def.playerSpawn();
        int y = surfaceY(world, p.x(), p.z(), p.y(), 6, 6, 2);
        if (y == Integer.MIN_VALUE) {
            plugin.getLogger().warning("No safe player spawn surface for map " + def.id() + " near " + p + "; using configured Y");
            y = p.y();
        }
        return new Location(world, p.x() + 0.5, y, p.z() + 0.5, def.playerYaw(), 0f);
    }

    public boolean hasSafePlayerSpawn(MapDefinition def, World world) {
        BlockPos p = def.playerSpawn();
        return surfaceY(world, p.x(), p.z(), p.y(), 6, 6, 2) != Integer.MIN_VALUE;
    }

    /** Derive a safe zombie spawn location (surface + jitter). */
    public Location resolveSpawn(MapDefinition def, World world, SpawnGroup group, BlockPos at) {
        var rnd = ThreadLocalRandom.current();
        int x = at.x() + rnd.nextInt(-Math.max(0, group.radius()), Math.max(1, group.radius()) + 1);
        int z = at.z() + rnd.nextInt(-Math.max(0, group.radius()), Math.max(1, group.radius()) + 1);
        int y = surfaceY(world, x, z, at.y(), group.maxDrop(), group.maxRise(), group.headroom());
        if (y == Integer.MIN_VALUE) y = at.y();
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    public int surfaceY(World world, int x, int z, int startY, int maxDrop, int maxRise, int headroom) {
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

    public static void lockDown(World world) {
        if (world.equals(Bukkit.getWorlds().get(0))) return;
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

    private static void copyTree(Path src, Path dst) throws IOException {
        Files.createDirectories(dst);
        try (var walk = Files.walk(src)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                Path target = dst.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
    }

    private static void unzip(Path zip, Path dst) throws IOException {
        Files.createDirectories(dst);
        Path normalizedDst = dst.toAbsolutePath().normalize();
        try (var fs = java.nio.file.FileSystems.newFileSystem(zip, (ClassLoader) null)) {
            Path root = fs.getPath("/");
            // detect single top-level folder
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
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }
}
