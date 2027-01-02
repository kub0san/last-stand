package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.argument.ArgumentParseException;
import dev.laststand.command.argument.ArgumentType;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.map.MapPackageService;
import dev.laststand.map.MapProblem;
import dev.laststand.map.MapSnapshotter;
import dev.laststand.map.MapStarter;
import dev.laststand.map.MapTemplates;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * In-game map authoring ("Map Studio") command nodes mounted directly under
 * {@code /laststand maps}. The session-based {@code studio} subtree and the lifecycle/file
 * commands (visit, apply, undo, snapshot, export, import) are added here task by task; every write
 * goes through {@code CommandDeps.studio()}.
 */
public final class MapStudioCommands {

    private MapStudioCommands() {}

    /** Every new node mounted under the maps group. */
    public static List<CommandNode> nodes(CommandDeps d) {
        List<CommandNode> nodes = new ArrayList<>();
        nodes.add(create(d));
        nodes.add(visit(d));
        nodes.add(leave(d));
        nodes.add(apply(d));
        nodes.add(undo(d));
        nodes.add(starter(d));
        nodes.add(snapshot(d));
        nodes.add(clone(d));
        nodes.add(delete(d));
        nodes.add(exportMap(d));
        nodes.add(importMap(d));
        nodes.add(StudioCommands.node(d));
        return List.copyOf(nodes);
    }

    static CommandNode exportMap(CommandDeps d) {
        return CommandNode.builder("export")
                .description("Export a map package to plugins/LastStand/map-exports/<id>-<timestamp>.zip (--with-world includes world/)")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("with-world", ArgumentTypes.literal("--with-world"), false)
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String id = ctx.args().getString("id");
                    boolean withWorld = ctx.args().has("with-world");
                    ctx.info("Exporting '" + id + "' off-thread...");
                    // World packages can be large: never walk/zip the world on the server thread (#132).
                    Bukkit.getScheduler().runTaskAsynchronously(d.plugin(), () -> {
                        String result = new MapPackageService(d.plugin(), d.catalog()).export(id, withWorld);
                        Bukkit.getScheduler().runTask(d.plugin(), () -> {
                            if (result.startsWith("Exported")) ctx.success(result);
                            else ctx.error(result);
                        });
                    });
                })
                .build();
    }

    /** Named {@code importMap} because {@code import} is a Java keyword. */
    static CommandNode importMap(CommandDeps d) {
        return CommandNode.builder("import")
                .description("Import a <file>.zip from plugins/LastStand/map-exports as a new map")
                .lobbyOnly(true)
                .arg("file", exportFile(d))
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String file = ctx.args().getString("file");
                    String result = new MapPackageService(d.plugin(), d.catalog())
                            .importPackage(file, d.maps() == null ? null : d.maps()::has);
                    if (result.startsWith("Imported")) {
                        String reload = d.lifecycle().reloadDefinitions();
                        if (reload.startsWith("Reloaded maps:")) ctx.success(result + " " + reload);
                        else ctx.error(result + " But the registry reload was refused: " + reload);
                    } else {
                        ctx.error(result);
                    }
                })
                .build();
    }

    private static ArgumentType<String> exportFile(CommandDeps d) {
        return new ArgumentType<>() {
            @Override
            public String parse(CommandContext context, String raw) {
                if (!MapPackageService.isSafeExportFileName(raw)) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Invalid package file '" + raw
                                    + "'; expected a single .zip filename inside plugins/LastStand/map-exports"),
                            context.usage());
                }
                return raw.trim();
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                if (d.plugin() == null || d.plugin().getDataFolder() == null) return List.of();
                File dir = new File(d.plugin().getDataFolder(), "map-exports");
                File[] files = dir.listFiles((parent, name) -> name.toLowerCase(Locale.ROOT).endsWith(".zip"));
                if (files == null) return List.of();
                List<String> names = new ArrayList<>();
                for (File file : files) if (file.isFile()) names.add(file.getName());
                return names;
            }
        };
    }

    static CommandNode clone(CommandDeps d) {
        return CommandNode.builder("clone")
                .description("Clone a map definition under a new id (fresh generated world on visit)")
                .lobbyOnly(true)
                .arg("source", ArgumentTypes.mapId())
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    if (d.studio() == null) {
                        ctx.error("Map studio is not available");
                        return;
                    }
                    String source = ctx.args().getString("source");
                    String target = ctx.args().getString("id");
                    File sourceFile = new File(d.catalog().mapDir(source), "map.yml");
                    if (!sourceFile.isFile()) {
                        ctx.error("Source map config not found: " + sourceFile);
                        return;
                    }
                    File targetDir = d.catalog().mapDir(target);
                    if (targetDir.exists() || d.maps().has(target)) {
                        ctx.error("Map folder '" + target + "' already exists.");
                        return;
                    }
                    String cloned;
                    try {
                        cloned = MapTemplates.cloneDefinition(
                                java.nio.file.Files.readString(sourceFile.toPath(),
                                        java.nio.charset.StandardCharsets.UTF_8), target);
                    } catch (IOException | IllegalArgumentException e) {
                        ctx.error("Could not clone map: " + e.getMessage());
                        return;
                    }
                    var saved = d.studio().store().save(target, cloned);
                    if (!saved.ok()) {
                        if (!saved.problems().isEmpty()) {
                            ctx.error("Clone refused: invalid map definition");
                            saved.problems().stream().filter(MapProblem::isError)
                                    .forEach(p -> ctx.info(" - " + p.message()));
                        } else {
                            ctx.error("Clone failed: " + saved.message());
                        }
                        return;
                    }
                    String reload = d.studio().reloadDefinitions();
                    if (reload.startsWith("Reloaded maps:")) {
                        ctx.success("Cloned '" + source + "' into '" + target
                                + "'. Next: /laststand maps visit " + target);
                    } else {
                        ctx.error("Cloned files for '" + target + "' but reload was refused: " + reload);
                    }
                })
                .build();
    }

    /** Three fixed positional args because flags are not skippable in the command framework. */
    static CommandNode delete(CommandDeps d) {
        return CommandNode.builder("delete")
                .description("Delete a map folder and its owned, unloaded world folder")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("confirm", ArgumentTypes.literal("--confirm"))
                .arg("confirm-id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String id = ctx.args().getString("id");
                    String confirm = ctx.args().getString("confirm-id");
                    if (!id.equals(confirm)) {
                        ctx.error("Confirmation id does not match: expected '" + id + "' twice.");
                        return;
                    }
                    String result = new MapPackageService(d.plugin(), d.catalog())
                            .delete(id, d.arena().definition().id());
                    if (result.startsWith("Deleted")) {
                        String reload = d.lifecycle().reloadDefinitions();
                        if (reload.startsWith("Reloaded maps:")) ctx.success(result);
                        else ctx.error(result + " But the registry reload was refused: " + reload);
                    } else {
                        ctx.error(result);
                    }
                })
                .build();
    }

    static CommandNode snapshot(CommandDeps d) {
        return CommandNode.builder("snapshot")
                .description("Save the built map world into maps/<id>/pristine.zip (async; for regenerate/sharing)")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId(), false)
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String id = ctx.args().has("id") ? ctx.args().getString("id") : d.arena().definition().id();
                    var def = d.maps().get(id);
                    if (def == null) {
                        ctx.error("Unknown map: " + id);
                        return;
                    }
                    org.bukkit.World world = d.plugin().getServer().getWorld(def.worldName());
                    if (world == null) {
                        ctx.error("World '" + def.worldName() + "' is not loaded; use /laststand maps visit " + id + " first.");
                        return;
                    }
                    ctx.info("Snapshotting " + id + " (saving world and zipping off-thread)...");
                    new MapSnapshotter(d.plugin(), d.catalog()).snapshot(def, world, result -> {
                        if (result.startsWith("Snapshot saved")) ctx.success(result);
                        else ctx.error(result);
                    });
                })
                .build();
    }

    /**
     * Re-stamps the deterministic starter/structure into the loaded map world. Argument order is
     * deliberately flag-first ({@code starter --confirm [id]}) because the framework parses
     * arguments positionally and optional arguments cannot be skipped.
     */
    static CommandNode starter(CommandDeps d) {
        return CommandNode.builder("starter")
                .description("Re-write the deterministic starter/structure into the map world (overwrites blocks at blueprint coordinates)")
                .lobbyOnly(true)
                .arg("confirm", ArgumentTypes.literal("--confirm"))
                .arg("id", ArgumentTypes.mapId(), false)
                .handler(ctx -> {
                    String id = ctx.args().has("id") ? ctx.args().getString("id") : d.arena().definition().id();
                    var def = d.maps().get(id);
                    if (def == null) {
                        ctx.error("Unknown map: " + id);
                        return;
                    }
                    org.bukkit.World world = d.plugin().getServer().getWorld(def.worldName());
                    if (world == null) {
                        ctx.error("World '" + def.worldName() + "' is not loaded; use /laststand maps visit " + id + " first.");
                        return;
                    }
                    try {
                        MapStarter.build(world, def);
                    } catch (RuntimeException e) {
                        ctx.error("Starter build failed: " + e.getMessage());
                        return;
                    }
                    ctx.success("Starter layout for '" + id + "' written into " + world.getName()
                            + ". Note: this overwrites any block at the blueprint coordinates.");
                })
                .build();
    }

    static CommandNode apply(CommandDeps d) {
        return CommandNode.builder("apply")
                .description("Reload map.yml and rebind the lobby arena to the edited definition (the edit -> test step)")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId(), false)
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String active = d.arena().definition().id();
                    String wanted = ctx.args().has("id") ? ctx.args().getString("id") : null;
                    if (wanted != null && !wanted.equalsIgnoreCase(active)) {
                        ctx.error("'" + wanted + "' is not the visited/active map ('" + active
                                + "'). Use /laststand maps visit " + wanted + " first.");
                        return;
                    }
                    String result = d.lifecycle().applyDefinition();
                    if (result.startsWith("Applied")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    static CommandNode undo(CommandDeps d) {
        return CommandNode.builder("undo")
                .description("Restore the most recent automatic backup of a map's map.yml")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId(), false)
                .handler(ctx -> {
                    if (d.studio() == null) {
                        ctx.error("Map studio is not available");
                        return;
                    }
                    String id = ctx.args().has("id")
                            ? ctx.args().getString("id") : d.arena().definition().id();
                    var restored = d.studio().store().undo(id);
                    if (!restored.ok()) {
                        ctx.error("Undo failed: " + restored.message());
                        return;
                    }
                    String reload = d.studio().reloadDefinitions();
                    if (reload.startsWith("Reloaded maps:")) {
                        ctx.success("Undid the last edit to " + id + " (" + reload + ")");
                    } else {
                        ctx.error("Restored the backup for " + id + " but the reload was refused: " + reload);
                    }
                })
                .build();
    }

    static CommandNode visit(CommandDeps d) {
        return CommandNode.builder("visit")
                .description("Activate a map and teleport you into its world to author it (switches active-map)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    String id = ctx.args().getString("id");
                    String ack = d.lifecycle().visit(player, id, result -> {
                        if (result.startsWith("Active map:") || result.startsWith("Map already active:")) {
                            ctx.success(result);
                        } else {
                            ctx.error(result);
                        }
                    });
                    if (ack != null) ctx.info(ack);
                })
                .build();
    }

    static CommandNode leave(CommandDeps d) {
        return CommandNode.builder("leave")
                .description("Teleport back to the lobby world after authoring")
                .playerOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    if (d.studio() == null) {
                        ctx.error("Map studio is not available");
                        return;
                    }
                    if (d.studio().lobby().teleport(player)) ctx.success("Returned to the lobby");
                    else ctx.error("Could not teleport to the lobby (is the lobby world loaded?)");
                })
                .build();
    }

    // ---- map lifecycle ----

    static CommandNode create(CommandDeps d) {
        return CommandNode.builder("create")
                .description("Create a new map folder and map.yml from a template (files only; then use maps visit <id>)")
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId())
                .arg("template", ArgumentTypes.choices(
                        List.of(MapTemplates.BLANK, MapTemplates.WAREHOUSE, MapTemplates.MINE)), false)
                .handler(ctx -> {
                    if (d.lifecycle().isMapOperationInProgress()) {
                        ctx.error("Map switch or regeneration in progress; wait for it to finish");
                        return;
                    }
                    String id = ctx.args().getString("id");
                    String template = ctx.args().has("template")
                            ? ctx.args().getString("template") : MapTemplates.BLANK;
                    File targetDir = d.catalog().mapDir(id);
                    if (targetDir.exists() || d.maps().has(id)) {
                        ctx.error("Map folder already exists: " + id + " (use /laststand maps clone to copy one)");
                        return;
                    }
                    try {
                        MapTemplates.create(d.catalog().mapsDir(), id, template);
                    } catch (IOException | IllegalArgumentException e) {
                        ctx.error("Could not create map: " + e.getMessage());
                        return;
                    }
                    String reload = d.lifecycle().reloadDefinitions();
                    if (reload.startsWith("Reloaded maps:")) {
                        ctx.success("Created map '" + id + "' from the " + template
                                + " template. Next: /laststand maps visit " + id);
                    } else {
                        ctx.error("Created files for '" + id + "' but the registry reload was refused: " + reload
                                + " (fix the file and run /laststand maps reload)");
                    }
                })
                .build();
    }
}
