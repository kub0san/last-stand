package dev.laststand.map;

import dev.laststand.map.MapDefinition.SpawnSurface;
import dev.laststand.core.BlockPos;
import dev.laststand.core.SpawnAnimation;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

/** Loads/unloads dedicated map worlds with explicit ownership and strict spawn resolution. */
public final class MapWorldManager implements MapWorldProvider {
    private static final String MARKER = "laststand-map.id";
    private static final Set<String> SERVER_WORLDS = Set.of("world", "world_nether", "world_the_end");

    private final JavaPlugin plugin;
    private final File mapsDir;
    private final MapPreview preview;
    private PristineRestore restore;

    public MapWorldManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mapsDir = new File(plugin.getDataFolder(), "maps");
        this.preview = new MapPreview(plugin);
    }

    public MapPreview preview() { return preview; }
    public void stopPreviews() { preview.stopAll(); }

    @Override
    public String name() { return "paper"; }

    @Override
    public boolean ownsWorld(String worldName) {
        if (isProtected(worldName)) return false;
        File folder = resolveWorldFolder(worldName);
        return hasMarker(folder);
    }

    @Override
    public boolean supportsPristineRestore() { return true; }

    public File mapsDir() { return mapsDir; }

    public File mapDir(String id) { return new File(mapsDir, MapIds.requireValid(id)); }

    public MapDefinition loadDefinition(String id) {
        File file = new File(mapDir(id), "map.yml");
        if (!file.isFile()) throw new IllegalStateException("Map config not found: " + file);
        return MapDefinition.load(file);
    }

    /** Ensures the world for this map is loaded. Installs pristine source or creates a void world only when absent. */
    public World ensureWorld(MapDefinition def) {
        String name = def.worldName();
        if (isProtectedWorld(name)) {
            throw new IllegalStateException("Refusing to use protected server world '" + name + "'");
        }
        World existing = Bukkit.getWorld(name);
        if (existing != null) {
            requireOwnership(def, existing.getWorldFolder());
            lockDown(existing);
            applyEnvironment(existing, def);
            return existing;
        }

        File worldFolder = resolveWorldFolder(name);
        boolean preExisting = looksLikeWorld(worldFolder.toPath());
        if (preExisting) {
            requireOwnership(def, worldFolder);
        } else {
            // no known world folder; install into preferred location
            worldFolder = preferredWorldFolder(name);
            try {
                installPristine(def, worldFolder.toPath());
            } catch (IOException e) {
                throw new IllegalStateException("Failed to install pristine world for map " + def.id() + ": " + e.getMessage(), e);
            }
            if (looksLikeWorld(worldFolder.toPath())) writeOwnershipMarker(def, worldFolder);
        }
        WorldCreator creator = new WorldCreator(name).keepSpawnLoaded(TriState.FALSE);
        boolean hasLevel = looksLikeWorld(worldFolder.toPath());
        if (!hasLevel) {
            plugin.getLogger().warning("No prebuilt world found for map " + def.id() + "; creating an empty void world. Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip");
            creator.environment(World.Environment.NORMAL).generator(new VoidGenerator());
        }
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("Could not load world " + name);
        if (!hasLevel) buildTestFloor(world, def);
        // Marker must be on the actual folder Bukkit created/loaded.
        writeOwnershipMarker(def, world.getWorldFolder());
        lockDown(world);
        applyEnvironment(world, def);
        return world;
    }

    /** Applies fixed map weather and initial sky time after lockDown freezes time and weather. */
    static void applyEnvironment(World world, MapDefinition def) {
        MapEnvironment env = def.environment();
        switch (env.weather()) {
            case RAIN -> { world.setStorm(true); world.setThundering(false); }
            case THUNDER -> { world.setStorm(true); world.setThundering(true); }
            case CLEAR -> { world.setStorm(false); world.setThundering(false); }
        }
        world.setTime(dev.laststand.core.SkyTime.offset(dev.laststand.core.SkyTime.DAY, env.timeOffset()));
    }

    /** Builds a simple flat floor for a fresh void test world so spawn points are usable. */
    private void buildTestFloor(World world, MapDefinition def) {
        int y = def.playerSpawns().stream().mapToInt(spawn -> spawn.at().y()).min().orElse(def.playerSpawn().y()) - 1;
        BlockPos min = def.bounds().min();
        BlockPos max = def.bounds().max();
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                world.getBlockAt(x, y, z).setType(org.bukkit.Material.STONE, false);
            }
        }
        // Simple side/back walls to keep the lane readable.
        for (int z = min.z(); z <= max.z(); z++) {
            wallColumn(world, min.x(), y + 1, z, 4);
            wallColumn(world, max.x(), y + 1, z, 4);
        }
        for (int x = min.x(); x <= max.x(); x++) {
            wallColumn(world, x, y + 1, max.z(), 4);
        }
        buildTestBase(world, def, y);
        plugin.getLogger().info("Built test floor for map " + def.id() + " at y=" + y);
    }

    private void wallColumn(World world, int x, int y, int z, int height) {
        for (int dy = 0; dy < height; dy++) {
            world.getBlockAt(x, y + dy, z).setType(org.bukkit.Material.STONE_BRICKS, false);
        }
    }

    /** Small base/shop marker around the core: simple shelter with a north-facing opening. */
    private void buildTestBase(World world, MapDefinition def, int floorY) {
        int cx = def.core().x();
        int cz = def.core().z();
        int top = floorY + 3;
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                boolean edge = x == cx - 2 || x == cx + 2 || z == cz - 2 || z == cz + 2;
                boolean door = z == cz - 2 && Math.abs(x - cx) <= 0; // opening toward zombies (-z)
                if (edge && !door) {
                    for (int y = floorY + 1; y <= top; y++) {
                        world.getBlockAt(x, y, z).setType(org.bukkit.Material.COBBLESTONE, false);
                    }
                }
            }
        }
        // Core marker inside the base.
        world.getBlockAt(cx, floorY, cz).setType(org.bukkit.Material.GLOWSTONE, false);
    }

    File resolveWorldFolder(String worldName) {
        World loaded = Bukkit.getWorld(worldName);
        if (loaded != null) return loaded.getWorldFolder();
        File preferred = preferredWorldFolder(worldName);
        if (new File(preferred, "level.dat").isFile()) return preferred;
        File root = new File(Bukkit.getWorldContainer(), worldName);
        if (new File(root, "level.dat").isFile()) return root;
        return preferred.exists() ? preferred : root;
    }

    private File preferredWorldFolder(String worldName) {
        File container = Bukkit.getWorldContainer();
        // Paper 1.21+ stores Bukkit-created worlds under <primary>/dimensions/minecraft/<name>
        String primary = Bukkit.getWorlds().isEmpty() ? "world" : Bukkit.getWorlds().get(0).getName();
        File dim = new File(container, primary + File.separator + "dimensions" + File.separator + "minecraft" + File.separator + worldName);
        if (dim.isDirectory()) return dim;
        return new File(container, worldName);
    }

    public boolean isProtected(String name) { return isProtectedWorld(name); }

    private boolean isProtectedWorld(String name) {
        if (SERVER_WORLDS.contains(name.toLowerCase(java.util.Locale.ROOT))) return true;
        String lobby = plugin.getConfig().getString("lobby.world");
        if (lobby != null && lobby.equalsIgnoreCase(name)) return true;
        World loaded = Bukkit.getWorld(name);
        if (loaded != null && !hasMarker(loaded.getWorldFolder())) return true;
        return false;
    }

    private boolean hasMarker(File worldFolder) {
        File marker = new File(worldFolder, MARKER);
        if (!marker.isFile()) {
            // legacy: marker may have been written to container root
            marker = new File(Bukkit.getWorldContainer(), worldFolder.getName() + File.separator + MARKER);
            if (!marker.isFile()) {
                // also check container root directly
                File legacy = new File(Bukkit.getWorldContainer(), worldFolder.getName());
                marker = new File(legacy, MARKER);
                if (!marker.isFile()) return false;
            }
        }
        try {
            String id = Files.readString(marker.toPath()).trim();
            return MapIds.isValid(id);
        } catch (IOException e) {
            return false;
        }
    }

    private void requireOwnership(MapDefinition def, File worldFolder) {
        File marker = new File(worldFolder, MARKER);
        if (!marker.isFile()) {
            throw new IllegalStateException("World '" + def.worldName() + "' has no " + MARKER
                    + " marker; refusing to claim an unowned world");
        }
        try {
            String owner = Files.readString(marker.toPath()).trim();
            if (!owner.equals(def.id())) {
                throw new IllegalStateException("World '" + def.worldName() + "' is owned by map '" + owner
                        + "', not '" + def.id() + "'");
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read world ownership marker: " + e.getMessage(), e);
        }
    }

    private void writeOwnershipMarker(MapDefinition def, File worldFolder) {
        try {
            Files.createDirectories(worldFolder.toPath());
            Files.writeString(new File(worldFolder, MARKER).toPath(), def.id());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write world ownership marker for " + def.id()
                    + ": " + e.getMessage(), e);
        }
    }

    public boolean hasPristine(MapDefinition def) {
        File dir = mapDir(def.id());
        return looksLikeWorld(new File(dir, "world").toPath()) || new File(dir, "pristine.zip").isFile();
    }

    static boolean looksLikeWorld(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return false;
        return Files.isRegularFile(dir.resolve("level.dat"))
                || Files.isDirectory(dir.resolve("region"))
                || Files.isRegularFile(dir.resolve("paper-world.yml"));
    }

    private void installPristine(MapDefinition def, Path worldFolder) throws IOException {
        File dir = mapDir(def.id());
        File worldDir = new File(dir, "world");
        File pristineZip = new File(dir, "pristine.zip");
        if (looksLikeWorld(worldDir.toPath())) {
            PristineRestore.copyTree(worldDir.toPath(), worldFolder);
            plugin.getLogger().info("Installed pristine world folder for map " + def.id());
        } else if (pristineZip.isFile()) {
            unzip(pristineZip.toPath(), worldFolder);
            plugin.getLogger().info("Extracted pristine.zip for map " + def.id());
        }
    }

    /** Staged world replacement. Backup is kept until commitRestore() is called after load/rebind. */
    public void restoreFromPristine(MapDefinition def) throws IOException {
        if (!hasPristine(def)) {
            throw new IOException("No pristine world source found (maps/" + def.id() + "/world or pristine.zip)");
        }
        File dir = mapDir(def.id());
        File worldDir = new File(dir, "world");
        File pristineZip = new File(dir, "pristine.zip");
        Path live = resolveWorldFolder(def.worldName()).toPath();
        Path staging = live.resolveSibling(live.getFileName() + ".restore_tmp");
        Path backup = live.resolveSibling(live.getFileName() + ".restore_bak");
        restore = new PristineRestore();
        try {
            restore.restore(live, staging, backup, stage -> {
                if (looksLikeWorld(worldDir.toPath())) PristineRestore.copyTree(worldDir.toPath(), stage);
                else unzip(pristineZip.toPath(), stage);
                writeOwnershipMarker(def, stage.toFile());
            });
        } catch (PristineRestore.RestoreRefusedException e) {
            restore = null; // refused before any disk change: no transaction is in flight
            throw e;
        }
    }

    /**
     * Best-effort backup cleanup after the restored world has loaded and runtime state was rebound.
     * The regeneration itself has already succeeded; a leftover backup only costs disk space, so a
     * deletion failure is logged instead of rolling back a working restore.
     */
    public void commitRestore(MapDefinition def) {
        if (restore != null) {
            Path live = resolveWorldFolder(def.worldName()).toPath();
            try {
                restore.commit(live.resolveSibling(live.getFileName() + ".restore_bak"));
            } catch (IOException e) {
                plugin.getLogger().warning("Regenerated " + def.id()
                        + " but could not delete its restore backup; remove " + def.worldName()
                        + ".restore_bak manually: " + e.getMessage());
            }
            restore = null;
        }
    }

    public void rollbackRestore(MapDefinition def) throws IOException {
        if (restore == null) return;
        Path live = resolveWorldFolder(def.worldName()).toPath();
        try {
            restore.rollback(live, live.resolveSibling(live.getFileName() + ".restore_bak"));
            restore = null; // only clear on success
        } catch (IOException e) {
            plugin.getLogger().severe("Restore rollback failed (backup kept for retry): " + e.getMessage());
            throw e;
        }
    }

    public void unloadWorld(String worldName, boolean save) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;
        if (isProtectedWorld(worldName)) return;
        boolean ok = Bukkit.unloadWorld(world, save);
        if (!ok) throw new IllegalStateException("Could not unload world " + worldName);
    }

    /** Strict: throws when any configured spawn point has no safe surface. */
    public Location resolvePlayerSpawn(MapDefinition def, World world) {
        return resolvePlayerSpawns(def, world).get(0);
    }

    /** Resolves every configured player spawn point to a safe surface; throws when any has none. */
    public java.util.List<Location> resolvePlayerSpawns(MapDefinition def, World world) {
        SpawnSurface surface = def.playerSurface();
        java.util.List<Location> out = new java.util.ArrayList<>();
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

    /** True only when every configured player spawn point has a safe surface. */
    public boolean hasSafePlayerSpawn(MapDefinition def, World world) {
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
        if (SERVER_WORLDS.contains(world.getName().toLowerCase(java.util.Locale.ROOT))) return;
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

    private static void unzip(Path zip, Path dst) throws IOException {
        Files.createDirectories(dst);
        Path normalizedDst = dst.toAbsolutePath().normalize();
        try (var fs = java.nio.file.FileSystems.newFileSystem(zip, (ClassLoader) null)) {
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
