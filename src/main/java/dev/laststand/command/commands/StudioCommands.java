package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.core.BlockPos;
import dev.laststand.map.author.AuthorSession;
import dev.laststand.map.author.MapStudio;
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

    static BlockPos blockPos(Player player) {
        var loc = player.getLocation();
        return new BlockPos(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }
}
