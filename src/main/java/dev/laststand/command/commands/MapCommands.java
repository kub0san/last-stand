package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapDefinition.SpawnSurface;
import dev.laststand.map.MapEditor;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.java.JavaPlugin;

/** /laststand maps management commands. */
public final class MapCommands {
    private MapCommands() {}

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("maps")
                .description("Manage data-driven maps")
                .permission(CommandPermission.ADMIN)
                .child(list(d))
                .child(info(d))
                .child(select(d))
                .child(reload(d))
                .child(validate(d))
                .child(regenerate(d))
                .child(edit(d))
                .build();
    }

    private static CommandNode list(CommandDeps d) {
        return CommandNode.builder("list")
                .description("List every map")
                .handler(ctx -> {
                    if (d.maps().all().isEmpty()) {
                        ctx.info("No maps found in plugins/LastStand/maps");
                        return;
                    }
                    for (MapDefinition def : d.maps().all()) {
                        String marker = def.id().equals(d.maps().activeId()) ? " (active)" : "";
                        ctx.info(def.id() + marker + " - " + def.displayName() + " world=" + def.worldName());
                    }
                })
                .build();
    }

    private static CommandNode info(CommandDeps d) {
        return CommandNode.builder("info")
                .description("Show one map's definition")
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    MapDefinition def = d.maps().get(id);
                    if (def == null) {
                        ctx.error("Unknown map: " + id);
                        return;
                    }
                    ctx.send(field("id", def.id()).append(Component.space())
                            .append(field("name", def.displayName())));
                    ctx.send(field("world", def.worldName()).append(Component.space())
                            .append(field("bounds", def.bounds().min() + " -> " + def.bounds().max())));
                    ctx.send(field("core", String.valueOf(def.core())).append(Component.space())
                            .append(field("playerSpawn", String.valueOf(def.playerSpawn()))));
                    ctx.info("playerSpawns=" + def.playerSpawns().size() + " strategy=" + def.playerSpawnStrategy()
                            + " spawnGroups=" + def.spawnGroups().size() + " noBuild=" + def.noBuild().size()
                            + " materials=" + def.buildMaterials().size());
                })
                .build();
    }

    private static CommandNode select(CommandDeps d) {
        return CommandNode.builder("select")
                .description("Activate another map")
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    String ack = d.lifecycle().activate(id, result -> deliverSelect(ctx, result));
                    if (ack != null) ctx.info(ack);
                })
                .build();
    }

    private static CommandNode reload(CommandDeps d) {
        return CommandNode.builder("reload")
                .description("Reload map definitions from disk")
                .handler(ctx -> {
                    String result = d.lifecycle().reloadDefinitions();
                    if (result.startsWith("Reloaded maps:")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode validate(CommandDeps d) {
        return CommandNode.builder("validate")
                .description("Validate one map's definition")
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    try {
                        MapDefinition def = MapDefinition.load(new File(d.catalog().mapDir(id), "map.yml"));
                        List<String> problems = validate(d, def);
                        if (problems.isEmpty()) ctx.success("PASS: " + def.id());
                        else {
                            ctx.error("FAIL: " + def.id());
                            problems.forEach(p -> ctx.info(" - " + p));
                        }
                    } catch (Exception e) {
                        ctx.error("FAIL: " + e.getMessage());
                    }
                })
                .build();
    }

    private static CommandNode regenerate(CommandDeps d) {
        return CommandNode.builder("regenerate")
                .description("Restore active map from pristine source (or soft reset)")
                .lobbyOnly(true)
                .handler(ctx -> {
                    String ack = d.lifecycle().regenerateActive(result -> deliverRegenerate(ctx, result));
                    if (ack != null) ctx.info(ack);
                })
                .build();
    }

    // ---- authoring / preview ----

    private static CommandNode edit(CommandDeps d) {
        return CommandNode.builder("edit")
                .description("Author map definitions from your location (full YAML rewrite: comments are not kept)")
                .child(editSetCore(d))
                .child(editAddSpawn(d))
                .child(editRemoveSpawn(d))
                .child(editAddSpawnGroup(d))
                .child(editAddRegion(d))
                .child(editRemoveRegion(d))
                .child(editPreview(d))
                .build();
    }

    private static CommandNode editSetCore(CommandDeps d) {
        return CommandNode.builder("set-core")
                .description("Set the core to your current position")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    var p = ctx.requirePlayer();
                    var at = blockPos(p.getLocation());
                    editMap(d, ctx, ctx.args().getString("id"), "set-core " + at,
                            yaml -> MapEditor.setCore(yaml, at));
                })
                .build();
    }

    private static CommandNode editAddSpawn(CommandDeps d) {
        return CommandNode.builder("add-spawn")
                .description("Add a player spawn at your position and facing")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    var p = ctx.requirePlayer();
                    var loc = p.getLocation();
                    var at = blockPos(loc);
                    editMap(d, ctx, ctx.args().getString("id"), "add-spawn " + at,
                            yaml -> MapEditor.addSpawn(yaml, at, loc.getYaw(), loc.getPitch()));
                })
                .build();
    }

    private static CommandNode editRemoveSpawn(CommandDeps d) {
        return CommandNode.builder("remove-spawn")
                .description("Remove a player spawn by 0-based index")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("index", ArgumentTypes.integer(0, 255))
                .handler(ctx -> {
                    int index = ctx.args().getInt("index");
                    editMap(d, ctx, ctx.args().getString("id"), "remove-spawn " + index,
                            yaml -> MapEditor.removeSpawn(yaml, index));
                })
                .build();
    }

    /** Adds a zombie spawn group at the admin's position (issue #52). */
    private static CommandNode editAddSpawnGroup(CommandDeps d) {
        return CommandNode.builder("add-spawn-group")
                .description("Add a zombie spawn group at your position (weight 1-10000, radius <= 256)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("group", ArgumentTypes.identifier())
                .arg("weight", ArgumentTypes.integer(1, 10000))
                .arg("radius", ArgumentTypes.integer(0, 256))
                .handler(ctx -> {
                    String gid = ctx.args().getString("group");
                    int weight = ctx.args().getInt("weight");
                    int radius = ctx.args().getInt("radius");
                    var at = blockPos(ctx.requirePlayer().getLocation());
                    editMap(d, ctx, ctx.args().getString("id"), "add-spawn-group " + gid,
                            yaml -> MapEditor.addSpawnGroup(yaml, gid, at, weight, radius));
                })
                .build();
    }

    private static CommandNode editAddRegion(CommandDeps d) {
        return CommandNode.builder("add-region")
                .description("Add a cube region centered on your position")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("region", ArgumentTypes.identifier())
                .arg("radius", ArgumentTypes.integer(0, 128))
                .handler(ctx -> {
                    int r = ctx.args().getInt("radius");
                    var c = blockPos(ctx.requirePlayer().getLocation());
                    var bounds = new dev.laststand.core.Cuboid(
                            new dev.laststand.core.BlockPos(c.x() - r, c.y() - r, c.z() - r),
                            new dev.laststand.core.BlockPos(c.x() + r, c.y() + r, c.z() + r));
                    String rid = ctx.args().getString("region");
                    var region = new dev.laststand.map.MapRegion(rid, bounds, Set.of(), Map.of());
                    editMap(d, ctx, ctx.args().getString("id"), "add-region " + rid,
                            yaml -> MapEditor.addRegion(yaml, region));
                })
                .build();
    }

    private static CommandNode editRemoveRegion(CommandDeps d) {
        return CommandNode.builder("remove-region")
                .description("Remove a region by id")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("region", ArgumentTypes.identifier())
                .handler(ctx -> {
                    String rid = ctx.args().getString("region");
                    editMap(d, ctx, ctx.args().getString("id"), "remove-region " + rid,
                            yaml -> MapEditor.removeRegion(yaml, rid));
                })
                .build();
    }

    private static CommandNode editPreview(CommandDeps d) {
        return CommandNode.builder("preview")
                .description("Show a particle wireframe of bounds, spawns and regions")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("seconds", ArgumentTypes.integer(1, 60))
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    int seconds = ctx.args().getInt("seconds");
                    try {
                        MapDefinition def = MapDefinition.load(new File(d.catalog().mapDir(id), "map.yml"));
                        // The renderer draws into the loaded Bukkit world; without this check the
                        // command reported success while MapPreview silently drew nothing (#140).
                        if (d.plugin().getServer().getWorld(def.worldName()) == null) {
                            ctx.error("World '" + def.worldName() + "' for map " + id
                                    + " is not loaded; select/activate it first (or load the world), then preview.");
                            return;
                        }
                        d.catalog().preview().start(ctx.requirePlayer(), def, seconds);
                        ctx.success("Previewing " + id + " for " + seconds + " seconds");
                    } catch (Exception e) {
                        ctx.error("Could not preview " + id + ": " + e.getMessage());
                    }
                })
                .build();
    }

    /**
     * Applies one YAML edit, validates the result before touching map.yml, then reloads map definitions.
     * Follows the full-rewrite policy documented on {@link MapEditor}.
     */
    private static void editMap(CommandDeps d, CommandContext ctx, String id, String label,
                                java.util.function.Function<String, String> transform) {
        File file = new File(d.catalog().mapDir(id), "map.yml");
        if (!file.isFile()) {
            ctx.error("Map config not found: " + file);
            return;
        }
        File temp = null;
        try {
            String edited = transform.apply(java.nio.file.Files.readString(file.toPath(), java.nio.charset.StandardCharsets.UTF_8));
            temp = File.createTempFile("laststand-map-", ".yml", file.getParentFile());
            java.nio.file.Files.writeString(temp.toPath(), edited, java.nio.charset.StandardCharsets.UTF_8);
            MapDefinition def = MapDefinition.load(temp);
            List<String> problems = validate(d, def).stream()
                    .filter(p -> !p.startsWith("warning:")).toList();
            if (!problems.isEmpty()) {
                ctx.error("Edit refused: invalid map definition");
                problems.forEach(p -> ctx.info(" - " + p));
                return;
            }
            java.nio.file.Files.writeString(file.toPath(), edited, java.nio.charset.StandardCharsets.UTF_8);
            String reload = d.lifecycle().reloadDefinitions();
            if (!reload.startsWith("Reloaded maps:")) {
                ctx.error("Edit applied to disk but could not be activated: " + reload);
                return;
            }
            ctx.success("Edited " + id + ": " + label + " (" + reload + ")");
        } catch (IllegalArgumentException | java.io.IOException e) {
            ctx.error("Edit failed: " + e.getMessage());
        } finally {
            if (temp != null) temp.delete();
        }
    }

    private static dev.laststand.core.BlockPos blockPos(org.bukkit.Location loc) {
        return new dev.laststand.core.BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    // ---- result classification ----

    /** Select reports success when a map becomes active or is already the active map. */
    static boolean isSelectSuccess(String result) {
        return result.startsWith("Active map:") || result.startsWith("Map already active:");
    }

    /** Regeneration succeeds on a pristine restore or the no-pristine soft reset. */
    static boolean isRegenerateSuccess(String result) {
        return result.startsWith("Regenerated map") || result.startsWith("Soft reset complete");
    }

    /**
     * Sends a map-switch outcome that arrives later on the main thread (async activation, #132):
     * classified by {@link #isSelectSuccess}, otherwise shown as an error.
     */
    private static void deliverSelect(CommandContext ctx, String result) {
        if (isSelectSuccess(result)) ctx.success(result);
        else ctx.error(result);
    }

    /**
     * Sends a regeneration outcome that arrives later on the main thread (async regeneration,
     * #132): classified by {@link #isRegenerateSuccess}, otherwise shown as an error.
     */
    private static void deliverRegenerate(CommandContext ctx, String result) {
        if (isRegenerateSuccess(result)) ctx.success(result);
        else ctx.error(result);
    }

    // ---- validation (mirrors the previous /laststand map validate) ----

    private static List<String> validate(CommandDeps d, MapDefinition def) {
        JavaPlugin plugin = d.plugin();
        List<String> problems = new ArrayList<>();
        if (!def.bounds().contains(def.core())) problems.add("core is outside bounds");
        for (int i = 0; i < def.playerSpawns().size(); i++) {
            if (!def.bounds().contains(def.playerSpawns().get(i).at())) {
                problems.add("player spawn " + i + " is outside bounds");
            }
        }
        if (def.spawnGroups().isEmpty()) problems.add("no spawn groups");
        if (def.buildMaterials().isEmpty()) problems.add("no build materials");
        if (def.worldName() == null || def.worldName().isBlank()) problems.add("world name is missing");
        if (plugin.getServer().getWorlds() != null && !plugin.getServer().getWorlds().isEmpty()
                && def.worldName().equalsIgnoreCase(plugin.getServer().getWorlds().get(0).getName())) {
            problems.add("world name points at primary server world");
        }
        for (MapDefinition other : d.maps().all()) {
            if (!other.id().equals(def.id()) && other.worldName().equalsIgnoreCase(def.worldName())) {
                problems.add("world name conflicts with map " + other.id());
            }
        }
        for (var g : def.spawnGroups()) {
            if (g.locations().isEmpty()) problems.add("spawn group " + g.id() + " has no locations");
            if (g.weight() <= 0) problems.add("spawn group " + g.id() + " has invalid weight");
            for (var loc : g.locations()) {
                if (!def.bounds().contains(loc)) problems.add("spawn " + g.id() + " location outside bounds: " + loc);
            }
        }
        org.bukkit.World world = plugin.getServer().getWorld(def.worldName());
        if (world != null) {
            SpawnSurface surface = def.playerSurface();
            for (int i = 0; i < def.playerSpawns().size(); i++) {
                var spawn = def.playerSpawns().get(i).at();
                int py = dev.laststand.map.MapWorldSupport.surfaceY(world, spawn.x(), spawn.z(), spawn.y(),
                        surface.maxDrop(), surface.maxRise(), surface.headroom());
                if (py == Integer.MIN_VALUE) problems.add("player spawn " + i + " has no safe surface near " + spawn);
            }
            for (var g : def.spawnGroups()) {
                for (var loc : g.locations()) {
                    int y = dev.laststand.map.MapWorldSupport.surfaceY(world, loc.x(), loc.z(), loc.y(),
                            g.maxDrop(), g.maxRise(), g.headroom());
                    if (y == Integer.MIN_VALUE) problems.add("spawn " + g.id() + " has no safe surface at " + loc);
                    else if (Math.abs(y - loc.y()) > g.tolerance()) problems.add("spawn " + g.id() + " surface Y " + y + " differs from configured Y " + loc.y() + " by more than tolerance " + g.tolerance());
                }
            }
        } else {
            problems.add("warning: world '" + def.worldName() + "' is not loaded; surface checks skipped");
        }
        return problems;
    }

    private static Component field(String label, String value) {
        return CommandMessages.field(label, value);
    }
}
