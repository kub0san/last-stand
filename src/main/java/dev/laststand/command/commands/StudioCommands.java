package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapEditor;
import dev.laststand.map.MapProblem;
import dev.laststand.map.MapRegion;
import dev.laststand.map.author.AuthorSession;
import dev.laststand.map.author.MapStudio;
import dev.laststand.map.author.we.WorldEditBridge;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * The {@code /laststand maps studio ...} subtree: session lifecycle, wand selection and the
 * spatial/path authoring actions added by later tasks. Every action targets the admin's active
 * session map, so the map id is not repeated on child commands.
 */
public final class StudioCommands {

    private StudioCommands() {}

    static CommandNode node(CommandDeps d) {
        // The studio root is a HANDLER-LESS GROUP on purpose: a node with both a handler and
        // children takes the argument-completion branch in CommandDispatcher and its subcommand
        // names never complete (and a map id could shadow a child). Entry is the `enter` leaf.
        return CommandNode.builder("studio")
                .description("In-game map studio: enter a session, capture points, record routes")
                .child(enter(d))
                .child(off(d))
                .child(wand(d))
                .child(status(d))
                .child(pos1(d))
                .child(pos2(d))
                .child(bounds(d))
                .child(region(d))
                .child(noBuild(d))
                .child(core(d))
                .child(ammo(d))
                .child(spawn(d))
                .child(spawnRemove(d))
                .child(group(d))
                .child(we(d))
                .child(problems(d))
                .child(tp(d))
                .child(preview(d))
                .build();
    }

    private static CommandNode enter(CommandDeps d) {
        return CommandNode.builder("enter")
                .description("Start a studio session for a map (defaults to the active map)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.mapId(), false)
                .handler(ctx -> enter(d, ctx))
                .build();
    }

    private static void enter(CommandDeps d, dev.laststand.command.CommandContext ctx) {
        Player player = ctx.requirePlayer();
        if (d.studio() == null) {
            ctx.error("Map studio is not available");
            return;
        }
        String id = ctx.args().has("id") ? ctx.args().getString("id") : d.arena().definition().id();
        if (d.maps().get(id) == null) {
            ctx.error("Unknown map: " + id + " (create it first with /laststand maps create " + id + ")");
            return;
        }
        String conflict = d.studio().startSession(player, id);
        if (conflict != null) {
            ctx.error(conflict);
            return;
        }
        d.studio().giveWandIfMissing(player);
        ctx.success("Studio active for '" + id + "'. Wand: left-click = corner 1, right-click = corner 2.");
        ctx.info("Then: studio bounds | studio region <id> | studio core | studio ammo | studio spawn | studio group <id>");
        ctx.info("Routes: studio path record <path-id> (walk the lane), then studio path stop.");
    }

    private static CommandNode off(CommandDeps d) {
        return CommandNode.builder("off")
                .description("Leave the studio and remove the wand")
                .playerOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    if (d.studio() != null) d.studio().endSession(player);
                    ctx.success("Studio closed; wand removed.");
                })
                .build();
    }

    private static CommandNode wand(CommandDeps d) {
        return CommandNode.builder("wand")
                .description("Give another studio selection wand")
                .playerOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    if (d.studio() == null) {
                        ctx.error("Map studio is not available");
                        return;
                    }
                    d.studio().giveWandIfMissing(player);
                    ctx.success("Studio wand added to your inventory.");
                })
                .build();
    }

    private static CommandNode status(CommandDeps d) {
        return CommandNode.builder("status")
                .description("Show your studio session, selection and recording state")
                .playerOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = d.studio() == null ? null : d.studio().session(player.getUniqueId());
                    if (session == null) {
                        ctx.info("No active studio session. Start one with /laststand maps studio <id>.");
                        return;
                    }
                    ctx.info("map=" + session.mapId() + " corner1=" + session.corner1()
                            + " corner2=" + session.corner2());
                    var selection = session.selection();
                    if (selection != null) {
                        int w = selection.max().x() - selection.min().x() + 1;
                        int h = selection.max().y() - selection.min().y() + 1;
                        int dep = selection.max().z() - selection.min().z() + 1;
                        ctx.info("selection " + w + "x" + h + "x" + dep + " min=" + selection.min() + " max=" + selection.max());
                    } else {
                        ctx.info("selection incomplete: set both wand corners (or studio pos1/pos2).");
                    }
                    ctx.info("recording=" + (session.recording() ? session.recordingPathId()
                            + " (" + session.recordingSamples().size() + " points)" : "off"));
                })
                .build();
    }

    private static CommandNode pos1(CommandDeps d) {
        return CommandNode.builder("pos1")
                .description("Set selection corner 1 to your current block position")
                .playerOnly(true)
                .handler(ctx -> setCorner(d, ctx, 1))
                .build();
    }

    private static CommandNode pos2(CommandDeps d) {
        return CommandNode.builder("pos2")
                .description("Set selection corner 2 to your current block position")
                .playerOnly(true)
                .handler(ctx -> setCorner(d, ctx, 2))
                .build();
    }

    private static void setCorner(CommandDeps d, dev.laststand.command.CommandContext ctx, int corner) {
        Player player = ctx.requirePlayer();
        MapStudio studio = d.studio();
        if (studio == null || studio.session(player.getUniqueId()) == null) {
            ctx.error("Open a studio session first: /laststand maps studio <id>");
            return;
        }
        BlockPos pos = blockPos(player);
        studio.setCorner(player, corner, pos);
        ctx.success("Corner " + corner + " set to " + pos);
    }

    // ---- cuboid geometry from the wand selection ----

    private static CommandNode bounds(CommandDeps d) {
        return CommandNode.builder("bounds")
                .description("Set the map bounds to your wand selection")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> withSelection(d, ctx, "Bounds",
                        (session, selection) -> yaml -> MapEditor.setBounds(yaml, selection)))
                .build();
    }

    private static CommandNode noBuild(CommandDeps d) {
        return CommandNode.builder("no-build")
                .description("Add an explicit no-build cuboid from your wand selection")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> withSelection(d, ctx, "No-build zone",
                        (session, selection) -> yaml -> MapEditor.addNoBuild(yaml, selection)))
                .build();
    }

    private static CommandNode region(CommandDeps d) {
        return CommandNode.builder("region")
                .description("Add a tagged region cuboid from your wand selection (tags: COMMA,SEPARATED)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.identifier())
                .arg("tags", ArgumentTypes.tags(), false)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    Cuboid selection = requireSelection(ctx, session);
                    if (selection == null) return;
                    String regionId = ctx.args().getString("id");
                    List<String> tags = List.of();
                    if (ctx.args().has("tags")) tags = ctx.args().get("tags");
                    MapRegion region = new MapRegion(regionId, selection, Set.copyOf(tags), Map.of());
                    writeSession(d, ctx, session, "Region '" + regionId + "'",
                            yaml -> MapEditor.addRegion(yaml, region));
                })
                .build();
    }

    // ---- point captures at the admin's position ----

    private static CommandNode core(CommandDeps d) {
        return CommandNode.builder("core")
                .description("Set the core/primary objective to your block position")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    BlockPos at = blockPos(player);
                    writeSession(d, ctx, session, "Core", yaml -> MapEditor.setCore(yaml, at));
                })
                .build();
    }

    private static CommandNode ammo(CommandDeps d) {
        return CommandNode.builder("ammo")
                .description("Set the ammo-box position and facing to your position/facing")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    BlockPos at = blockPos(player);
                    float yaw = snapCardinalYaw(player.getLocation().getYaw());
                    writeSession(d, ctx, session, "Ammo box", yaml -> MapEditor.setAmmo(yaml, at, yaw));
                })
                .build();
    }

    private static CommandNode spawn(CommandDeps d) {
        return CommandNode.builder("spawn")
                .description("Add a player spawn at your position and facing")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    var location = player.getLocation();
                    BlockPos at = blockPos(player);
                    writeSession(d, ctx, session, "Player spawn",
                            yaml -> MapEditor.addSpawn(yaml, at, location.getYaw(), location.getPitch()));
                })
                .build();
    }

    private static CommandNode spawnRemove(CommandDeps d) {
        return CommandNode.builder("spawn-remove")
                .description("Remove a player spawn by 0-based index")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("index", ArgumentTypes.integer(0, 255))
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    int index = ctx.args().getInt("index");
                    writeSession(d, ctx, session, "Remove player spawn #" + index,
                            yaml -> MapEditor.removeSpawn(yaml, index));
                })
                .build();
    }

    private static CommandNode group(CommandDeps d) {
        return CommandNode.builder("group")
                .description("Add a zombie spawn group at your position (default weight 2, radius 2)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("id", ArgumentTypes.identifier())
                .arg("weight", ArgumentTypes.integer(1, 10000), false)
                .arg("radius", ArgumentTypes.integer(0, 256), false)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    String groupId = ctx.args().getString("id");
                    int weight = ctx.args().has("weight") ? ctx.args().getInt("weight") : 2;
                    int radius = ctx.args().has("radius") ? ctx.args().getInt("radius") : 2;
                    BlockPos at = blockPos(player);
                    writeSession(d, ctx, session, "Spawn group '" + groupId + "'",
                            yaml -> MapEditor.addSpawnGroup(yaml, groupId, at, weight, radius));
                })
                .build();
    }

    private static CommandNode we(CommandDeps d) {
        return CommandNode.builder("we")
                .description("Import your WorldEdit/FAWE cuboid selection as the studio selection")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    if (!WorldEditBridge.available()) {
                        ctx.error("WorldEdit/FAWE is not installed; use the studio golden-axe wand instead.");
                        return;
                    }
                    try {
                        Cuboid selection = WorldEditBridge.cuboid(player);
                        session.setCorner1(selection.min());
                        session.setCorner2(selection.max());
                        int w = selection.max().x() - selection.min().x() + 1;
                        int h = selection.max().y() - selection.min().y() + 1;
                        int dep = selection.max().z() - selection.min().z() + 1;
                        ctx.success("Imported WorldEdit cuboid " + w + "x" + h + "x" + dep
                                + ". Run studio bounds, region <id> or no-build.");
                    } catch (IllegalArgumentException expected) {
                        ctx.error(expected.getMessage());
                    } catch (Exception e) {
                        ctx.error("Could not read the WorldEdit selection: " + e.getMessage());
                    }
                })
                .build();
    }

    // ---- validation feedback and navigation ----

    private static CommandNode problems(CommandDeps d) {
        return CommandNode.builder("problems")
                .description("List the latest validation problems; click a located one to teleport")
                .playerOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    List<MapProblem> problems = session.lastProblems();
                    if (problems.isEmpty()) {
                        ctx.success("No validation problems recorded. Make a capture or run maps validate <id>.");
                        return;
                    }
                    int index = 0;
                    for (MapProblem problem : problems) {
                        index++;
                        String tag = problem.isError() ? "[ERROR] " : "[WARN] ";
                        Component line = Component.text(index + ". " + tag + problem.message());
                        if (problem.at() != null) {
                            BlockPos at = problem.at();
                            String command = "/laststand maps studio tp " + at.x() + " " + at.y() + " " + at.z();
                            line = line.clickEvent(ClickEvent.runCommand(command))
                                    .hoverEvent(HoverEvent.showText(Component.text("Click to teleport to " + at)));
                        }
                        ctx.send(line);
                    }
                })
                .build();
    }

    private static CommandNode tp(CommandDeps d) {
        return CommandNode.builder("tp")
                .description("Teleport to coordinates in the studio map world")
                .playerOnly(true)
                .arg("x", ArgumentTypes.integer(-30_000_000, 30_000_000))
                .arg("y", ArgumentTypes.integer(-30_000_000, 30_000_000))
                .arg("z", ArgumentTypes.integer(-30_000_000, 30_000_000))
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    int x = ctx.args().getInt("x");
                    int y = ctx.args().getInt("y");
                    int z = ctx.args().getInt("z");
                    Location destination = new Location(player.getWorld(), x + 0.5, y, z + 0.5);
                    player.teleport(destination);
                    ctx.success("Teleported to " + x + " " + y + " " + z);
                })
                .build();
    }

    private static CommandNode preview(CommandDeps d) {
        return CommandNode.builder("preview")
                .description("Particle preview of the studio map (bounds, spawns, paths omitted here, problems)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("seconds", ArgumentTypes.integer(1, 60), false)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    int seconds = ctx.args().has("seconds") ? ctx.args().getInt("seconds") : 20;
                    MapDefinition def = d.maps().get(session.mapId());
                    if (def == null) {
                        ctx.error("Unknown map: " + session.mapId());
                        return;
                    }
                    if (d.plugin().getServer().getWorld(def.worldName()) == null) {
                        ctx.error("World '" + def.worldName() + "' is not loaded; visit the map first.");
                        return;
                    }
                    List<MapProblem> problems = d.studio().validator().validate(def);
                    session.setLastProblems(problems);
                    d.catalog().preview().start(player, def, seconds, problems);
                    long errors = problems.stream().filter(MapProblem::isError).count();
                    ctx.success("Previewing " + def.id() + " for " + seconds + "s (" + errors + " errors).");
                })
                .build();
    }

    /** Snaps yaw to the nearest of four cardinal facings (same rule as the debug ammo-box snippet). */
    static float snapCardinalYaw(float yaw) {
        return Math.floorMod(Math.round((yaw + 180f) / 90f), 4) * 90f;
    }

    /** Functional interface for selection-based YAML edits. */
    @FunctionalInterface
    private interface SelectionEdit {
        java.util.function.UnaryOperator<String> apply(AuthorSession session, Cuboid selection);
    }

    private static void withSelection(CommandDeps d, CommandContext ctx, String label, SelectionEdit edit) {
        Player player = ctx.requirePlayer();
        AuthorSession session = requireSession(d, ctx, player);
        if (session == null) return;
        Cuboid selection = requireSelection(ctx, session);
        if (selection == null) return;
        writeSession(d, ctx, session, label, edit.apply(session, selection));
    }

    private static void writeSession(CommandDeps d, CommandContext ctx, AuthorSession session,
                                       String label, java.util.function.UnaryOperator<String> transform) {
        MapStudio.WriteResult result = d.studio().write(session.mapId(), transform);
        if (result.save() != null) session.setLastProblems(result.save().problems());
        reportWrite(ctx, result, label);
    }

    static AuthorSession requireSession(CommandDeps d, CommandContext ctx, Player player) {
        AuthorSession session = d.studio() == null ? null : d.studio().session(player.getUniqueId());
        if (session == null) {
            ctx.error("Open a studio session first: /laststand maps studio enter <id>");
        }
        return session;
    }

    private static Cuboid requireSelection(CommandContext ctx, AuthorSession session) {
        Cuboid selection = session.selection();
        if (selection == null) {
            ctx.error("Set both wand corners first (left/right click a block, or studio pos1/pos2).");
        }
        return selection;
    }

    static void reportWrite(CommandContext ctx, MapStudio.WriteResult result, String label) {
        if (!result.saved()) {
            if (result.save() != null && !result.save().problems().isEmpty()) {
                ctx.error(label + " refused: invalid map definition");
                result.save().problems().stream().filter(MapProblem::isError)
                        .forEach(p -> ctx.info(" - " + p.message()));
            } else {
                ctx.error(label + " failed: " + (result.save() == null ? "unknown error" : result.save().message()));
            }
            return;
        }
        if (result.activated()) ctx.success(label + " saved to the map and reloaded.");
        else ctx.error(label + " saved, but the reload was refused: " + result.reload());
    }

    static BlockPos blockPos(Player player) {
        var loc = player.getLocation();
        return new BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }
}
