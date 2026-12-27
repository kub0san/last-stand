package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapDefinition.SpawnSurface;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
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
                    String result = d.lifecycle().activate(id);
                    if (isSelectSuccess(result)) ctx.success(result);
                    else ctx.error(result);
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
                        MapDefinition def = MapDefinition.load(new File(d.worlds().mapDir(id), "map.yml"));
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
                    String result = d.lifecycle().regenerateActive();
                    if (isRegenerateSuccess(result)) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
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
                int py = surfaceY(world, spawn.x(), spawn.z(), spawn.y(),
                        surface.maxDrop(), surface.maxRise(), surface.headroom());
                if (py == Integer.MIN_VALUE) problems.add("player spawn " + i + " has no safe surface near " + spawn);
            }
            for (var g : def.spawnGroups()) {
                for (var loc : g.locations()) {
                    int y = surfaceY(world, loc.x(), loc.z(), loc.y(), g.maxDrop(), g.maxRise(), g.headroom());
                    if (y == Integer.MIN_VALUE) problems.add("spawn " + g.id() + " has no safe surface at " + loc);
                    else if (Math.abs(y - loc.y()) > g.tolerance()) problems.add("spawn " + g.id() + " surface Y " + y + " differs from configured Y " + loc.y() + " by more than tolerance " + g.tolerance());
                }
            }
        } else {
            problems.add("warning: world '" + def.worldName() + "' is not loaded; surface checks skipped");
        }
        return problems;
    }

    private static int surfaceY(org.bukkit.World world, int x, int z, int startY, int maxDrop, int maxRise, int headroom) {
        java.util.function.IntPredicate solid = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.getType().isSolid() && !b.isLiquid();
        };
        java.util.function.IntPredicate clear = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.isPassable() && !b.isLiquid();
        };
        return dev.laststand.core.SpawnAnimation.ground(startY, Math.max(0, maxDrop), Math.max(0, maxRise), Math.max(1, headroom), solid, clear);
    }

    private static Component field(String label, String value) {
        return CommandMessages.field(label, value);
    }
}
