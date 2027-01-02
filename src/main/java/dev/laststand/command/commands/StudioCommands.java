package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.WaypointSimplifier;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapEditor;
import dev.laststand.map.MapPath;
import dev.laststand.map.MapProblem;
import dev.laststand.map.MapRegion;
import dev.laststand.map.MapWorldSupport;
import dev.laststand.map.author.AuthorSession;
import dev.laststand.map.author.MapStudio;
import dev.laststand.map.author.we.WorldEditBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Location;
import org.bukkit.World;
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
                .child(pathGroup(d))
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
                .lobbyOnly(true)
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
                        ctx.info("No active studio session. Start one with /laststand maps studio enter <id>.");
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
        AuthorSession session = studio == null ? null : studio.session(player.getUniqueId());
        if (session == null) {
            ctx.error("Open a studio session first: /laststand maps studio enter <id>");
            return;
        }
        if (requireSessionWorld(d, ctx, player, session) == null) return;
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
                    if (session == null || requireSessionWorld(d, ctx, player, session) == null) return;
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
                    if (session == null || requireSessionWorld(d, ctx, player, session) == null) return;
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
                    if (session == null || requireSessionWorld(d, ctx, player, session) == null) return;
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
                    if (session == null || requireSessionWorld(d, ctx, player, session) == null) return;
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
                    World world = requireSessionWorld(d, ctx, player, session);
                    if (world == null) return;
                    int x = ctx.args().getInt("x");
                    int y = ctx.args().getInt("y");
                    int z = ctx.args().getInt("z");
                    Location destination = new Location(world, x + 0.5, y, z + 0.5);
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

    // ---- path authoring (walk-to-record routes) ----

    /** Handler-less group so subcommand tab-completion works (no handler on a parent with children). */
    private static CommandNode pathGroup(CommandDeps d) {
        return CommandNode.builder("path")
                .description("Record, edit, check and preview zombie routes")
                .child(pathRecord(d))
                .child(pathStop(d))
                .child(pathCancel(d))
                .child(pathAdd(d))
                .child(pathDelete(d))
                .child(pathAddWp(d))
                .child(pathDelWp(d))
                .child(pathCheck(d))
                .child(pathPreview(d))
                .build();
    }

    private static CommandNode pathRecord(CommandDeps d) {
        return CommandNode.builder("record")
                .description("Walk a lane to record its waypoints (stop with studio path stop)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier())
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null || requireSessionWorld(d, ctx, player, session) == null) return;
                    if (session.recording()) {
                        ctx.error("Already recording '" + session.recordingPathId()
                                + "'; run studio path stop or studio path cancel first.");
                        return;
                    }
                    String pathId = ctx.args().getString("path-id");
                    d.studio().startRecording(session, pathId);
                    ctx.success("Recording route '" + pathId + "'. Walk the lane, then run studio path stop.");
                })
                .build();
    }

    private static CommandNode pathStop(CommandDeps d) {
        return CommandNode.builder("stop")
                .description("Simplify the recorded samples and save the route waypoints")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    if (!session.recording()) {
                        ctx.error("No recording in progress; start one with studio path record <path-id>.");
                        return;
                    }
                    String pathId = session.recordingPathId();
                    List<BlockPos> samples = List.copyOf(session.recordingSamples());
                    if (samples.isEmpty()) {
                        session.cancelRecording();
                        ctx.error("No points were sampled; run studio path record <path-id> and walk the lane.");
                        return;
                    }
                    MapDefinition def = d.maps().get(session.mapId());
                    if (def == null) {
                        ctx.error("Unknown map: " + session.mapId());
                        return;
                    }
                    List<BlockPos> waypoints = WaypointSimplifier.simplify(samples, 1.0, 6);
                    for (BlockPos p : waypoints) {
                        if (!def.bounds().contains(p)) {
                            session.cancelRecording();
                            ctx.error("Recorded waypoint " + p + " is outside bounds "
                                    + def.bounds().min() + ".." + def.bounds().max()
                                    + "; stay inside the arena and record again.");
                            return;
                        }
                    }
                    int rawCount = samples.size();
                    MapStudio.WriteResult written = writeSession(d, ctx, session, "Path '" + pathId + "'",
                            yaml -> MapEditor.upsertPath(yaml, pathId, waypoints, null));
                    if (written.saved()) {
                        session.cancelRecording();
                        session.removePathDraft(pathId);
                        ctx.info("Saved " + waypoints.size() + " waypoints from " + rawCount
                                + " raw samples. Preview with studio path preview " + pathId + ".");
                    }
                })
                .build();
    }

    private static CommandNode pathCancel(CommandDeps d) {
        return CommandNode.builder("cancel")
                .description("Discard the in-progress route recording")
                .playerOnly(true)
                .lobbyOnly(true)
                .handler(ctx -> {
                    AuthorSession session = requireSession(d, ctx, ctx.requirePlayer());
                    if (session == null) return;
                    boolean wasRecording = session.recording();
                    session.cancelRecording();
                    ctx.success(wasRecording ? "Route recording discarded." : "No recording in progress.");
                })
                .build();
    }

    private static CommandNode pathAdd(CommandDeps d) {
        return CommandNode.builder("add")
                .description("Create an empty path draft (needs a waypoint before it can be saved)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier())
                .handler(ctx -> {
                    AuthorSession session = requireSession(d, ctx, ctx.requirePlayer());
                    if (session == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    String pathId = ctx.args().getString("path-id");
                    if (def != null && def.path(pathId) != null) {
                        ctx.error("Path '" + pathId + "' already exists; use studio path add-wp or path record.");
                        return;
                    }
                    if (session.isPathDraft(pathId)) {
                        ctx.error("Path '" + pathId + "' is already a draft; add a waypoint with studio path add-wp.");
                        return;
                    }
                    session.addPathDraft(pathId);
                    ctx.success("Draft path '" + pathId + "' created. Add its first waypoint with studio path add-wp "
                            + pathId + " or record it with studio path record " + pathId + ".");
                })
                .build();
    }

    private static CommandNode pathDelete(CommandDeps d) {
        return CommandNode.builder("delete")
                .description("Delete a path (refused while a spawn group binds it)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier())
                .handler(ctx -> {
                    AuthorSession session = requireSession(d, ctx, ctx.requirePlayer());
                    if (session == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    String pathId = ctx.args().getString("path-id");
                    if (def == null || def.path(pathId) == null) {
                        ctx.error("Unknown path '" + pathId + "' in " + session.mapId());
                        return;
                    }
                    List<String> bound = new ArrayList<>();
                    for (var group : def.spawnGroups()) {
                        if (group.path().equalsIgnoreCase(pathId)) bound.add(group.id());
                    }
                    if (!bound.isEmpty()) {
                        ctx.error("Cannot delete path '" + pathId + "'; bound by spawn group(s): "
                                + String.join(", ", bound));
                        return;
                    }
                    writeSession(d, ctx, session, "Delete path '" + pathId + "'",
                            yaml -> MapEditor.removePath(yaml, pathId));
                    session.removePathDraft(pathId);
                })
                .build();
    }

    private static CommandNode pathAddWp(CommandDeps d) {
        return CommandNode.builder("add-wp")
                .description("Insert your position as a path waypoint (append when index omitted)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier())
                .arg("index", ArgumentTypes.integer(0, 512), false)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    if (requireSessionWorld(d, ctx, player, session) == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    if (def == null) {
                        ctx.error("Unknown map: " + session.mapId());
                        return;
                    }
                    String pathId = ctx.args().getString("path-id");
                    BlockPos at = blockPos(player);
                    MapPath path = def.path(pathId);
                    if (path == null) {
                        if (!session.isPathDraft(pathId)) {
                            ctx.error("Unknown path '" + pathId + "'; create it first with studio path add "
                                    + pathId + " or studio path record " + pathId + ".");
                            return;
                        }
                        if (ctx.args().has("index") && ctx.args().getInt("index") != 0) {
                            ctx.error("Draft path '" + pathId + "' has no waypoints; index must be 0.");
                            return;
                        }
                        MapStudio.WriteResult written = writeSession(d, ctx, session, "Path '" + pathId + "'",
                                yaml -> MapEditor.upsertPath(yaml, pathId, List.of(at), null));
                        if (written.saved()) session.removePathDraft(pathId);
                        return;
                    }
                    int index = ctx.args().has("index") ? ctx.args().getInt("index") : path.waypoints().size();
                    if (index > path.waypoints().size()) {
                        ctx.error("Waypoint index " + index + " out of range for path '" + pathId
                                + "' with " + path.waypoints().size() + " waypoint(s).");
                        return;
                    }
                    writeSession(d, ctx, session, "Waypoint " + index + " of '" + pathId + "'",
                            yaml -> MapEditor.insertWaypoint(yaml, pathId, index, at));
                })
                .build();
    }

    private static CommandNode pathDelWp(CommandDeps d) {
        return CommandNode.builder("del-wp")
                .description("Delete a waypoint from a path by 0-based index")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier())
                .arg("index", ArgumentTypes.integer(0, 512))
                .handler(ctx -> {
                    AuthorSession session = requireSession(d, ctx, ctx.requirePlayer());
                    if (session == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    String pathId = ctx.args().getString("path-id");
                    MapPath path = def == null ? null : def.path(pathId);
                    if (path == null) {
                        ctx.error("Unknown path '" + pathId + "' in " + session.mapId());
                        return;
                    }
                    if (path.waypoints().size() <= 1) {
                        ctx.error("Cannot remove the only waypoint of '" + pathId
                                + "'; delete the path instead with studio path delete " + pathId);
                        return;
                    }
                    int index = ctx.args().getInt("index");
                    writeSession(d, ctx, session, "Remove waypoint " + index + " of '" + pathId + "'",
                            yaml -> MapEditor.removeWaypoint(yaml, pathId, index));
                })
                .build();
    }

    private static CommandNode pathCheck(CommandDeps d) {
        return CommandNode.builder("check")
                .description("Report surface/headroom and segment sanity for a path (or all paths)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier(), false)
                .handler(ctx -> {
                    AuthorSession session = requireSession(d, ctx, ctx.requirePlayer());
                    if (session == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    if (def == null) {
                        ctx.error("Unknown map: " + session.mapId());
                        return;
                    }
                    World world = d.plugin().getServer().getWorld(def.worldName());
                    if (world == null) {
                        ctx.error("World '" + def.worldName() + "' is not loaded; visit the map first.");
                        return;
                    }
                    List<MapPath> routes = ctx.args().has("path-id")
                            ? (def.path(ctx.args().getString("path-id")) == null
                                    ? null : List.of(def.path(ctx.args().getString("path-id"))))
                            : def.paths();
                    if (routes == null || routes.isEmpty()) {
                        ctx.error("No paths to check.");
                        return;
                    }
                    for (MapPath route : routes) {
                        List<BlockPos> wps = route.waypoints();
                        int issues = 0;
                        ctx.info("Path '" + route.id() + "' (" + wps.size() + " waypoints):");
                        for (int i = 0; i < wps.size(); i++) {
                            BlockPos p = wps.get(i);
                            int surface = MapWorldSupport.surfaceY(world, p.x(), p.z(), p.y(), 4, 4, 3);
                            if (surface == Integer.MIN_VALUE) {
                                issues++;
                                ctx.info(" - [" + i + "] " + p + " NO SAFE SURFACE");
                            } else {
                                String note = Math.abs(surface - p.y()) > 4
                                        ? " (surface Y " + surface + ", delta " + (surface - p.y()) + ")" : "";
                                ctx.info(" - [" + i + "] " + p + note);
                            }
                            if (i > 0) {
                                BlockPos prev = wps.get(i - 1);
                                double segment = Math.sqrt(
                                        Math.pow(p.x() - prev.x(), 2)
                                                + Math.pow(p.y() - prev.y(), 2)
                                                + Math.pow(p.z() - prev.z(), 2));
                                if (segment > 12.0 || Math.abs(p.y() - prev.y()) > 3) {
                                    issues++;
                                    ctx.info("   segment " + (i - 1) + "->" + i + " length="
                                            + String.format(java.util.Locale.ROOT, "%.1f", segment)
                                            + " dY=" + (p.y() - prev.y()) + " (review spacing/ramps)");
                                }
                            }
                        }
                        ctx.info("Path '" + route.id() + "' review flags: " + issues);
                    }
                })
                .build();
    }

    private static CommandNode pathPreview(CommandDeps d) {
        return CommandNode.builder("preview")
                .description("Draw path polylines and waypoint markers (1-60 s)")
                .playerOnly(true)
                .lobbyOnly(true)
                .arg("path-id", ArgumentTypes.identifier(), false)
                .arg("seconds", ArgumentTypes.integer(1, 60), false)
                .handler(ctx -> {
                    Player player = ctx.requirePlayer();
                    AuthorSession session = requireSession(d, ctx, player);
                    if (session == null) return;
                    MapDefinition def = d.maps().get(session.mapId());
                    if (def == null) {
                        ctx.error("Unknown map: " + session.mapId());
                        return;
                    }
                    if (d.plugin().getServer().getWorld(def.worldName()) == null) {
                        ctx.error("World '" + def.worldName() + "' is not loaded; visit the map first.");
                        return;
                    }
                    int seconds = ctx.args().has("seconds") ? ctx.args().getInt("seconds") : 20;
                    List<MapPath> routes;
                    if (ctx.args().has("path-id")) {
                        String pathId = ctx.args().getString("path-id");
                        MapPath route = def.path(pathId);
                        if (route == null) {
                            ctx.error("Unknown path '" + pathId + "' in " + def.id());
                            return;
                        }
                        routes = List.of(route);
                    } else {
                        routes = def.paths();
                        if (routes.isEmpty()) {
                            ctx.error("No paths to preview in " + def.id());
                            return;
                        }
                    }
                    List<MapProblem> problems = d.studio().validator().validate(def);
                    session.setLastProblems(problems);
                    d.catalog().preview().start(player, def, seconds, problems, routes);
                    ctx.success("Previewing " + routes.size() + " path(s) for " + seconds + "s.");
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

    private static MapStudio.WriteResult writeSession(CommandDeps d, CommandContext ctx, AuthorSession session,
                                       String label, java.util.function.UnaryOperator<String> transform) {
        MapStudio.WriteResult result = d.studio().write(session.mapId(), transform);
        if (result.save() != null) session.setLastProblems(result.save().problems());
        reportWrite(ctx, result, label);
        return result;
    }

    /**
     * Ensures the admin is physically inside the session map's loaded world before capturing any
     * player-relative coordinates or teleporting to map coordinates.
     */
    static World requireSessionWorld(CommandDeps d, CommandContext ctx, Player player, AuthorSession session) {
        MapDefinition def = d.maps().get(session.mapId());
        World world = def == null ? null : d.plugin().getServer().getWorld(def.worldName());
        if (world == null || !player.getWorld().equals(world)) {
            ctx.error("You must be inside '" + (def == null ? session.mapId() : def.worldName())
                    + "' to use this studio action; run /laststand maps visit " + session.mapId() + " first.");
            return null;
        }
        return world;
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
