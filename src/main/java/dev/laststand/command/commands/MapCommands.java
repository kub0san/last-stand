package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapEditor;
import dev.laststand.map.MapProblem;
import dev.laststand.map.MapValidator;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;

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
                        List<MapProblem> problems = new MapValidator(d.plugin(), d.maps()).validate(def);
                        long errors = problems.stream().filter(MapProblem::isError).count();
                        long warnings = problems.size() - errors;
                        if (errors == 0) {
                            ctx.success("PASS: " + def.id() + (warnings == 0 ? "" : " (" + warnings + " warning(s))"));
                        } else {
                            ctx.error("FAIL: " + def.id() + " — " + errors + " error(s), " + warnings + " warning(s)");
                        }
                        problems.forEach(p -> ctx.info(" - " + (p.isError() ? "[ERROR] " : "[WARN] ") + p.message()));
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
            List<MapProblem> problems = new MapValidator(d.plugin(), d.maps()).validate(def);
            List<MapProblem> errors = problems.stream().filter(MapProblem::isError).toList();
            if (!errors.isEmpty()) {
                ctx.error("Edit refused: invalid map definition");
                errors.forEach(p -> ctx.info(" - " + p.message()));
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

    private static Component field(String label, String value) {
        return CommandMessages.field(label, value);
    }
}
