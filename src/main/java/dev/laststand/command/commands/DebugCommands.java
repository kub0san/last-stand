package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.core.Match;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** /laststand diagnostics commands. */
public final class DebugCommands {
    private DebugCommands() {}

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("debug")
                .description("Diagnostics and map administration")
                .permission(CommandPermission.ADMIN)
                .child(status(d))
                .child(ammobox(d))
                .build();
    }

    private static CommandNode status(CommandDeps d) {
        return CommandNode.builder("status")
                .description("Show match and world state")
                .handler(ctx -> statusLines(ctx, d))
                .build();
    }

    private static CommandNode ammobox(CommandDeps d) {
        return CommandNode.builder("ammobox")
                .description("Show the ammo box stock and the map.yml lines for your position")
                .handler(ctx -> {
                    var def = d.arena().definition();
                    ctx.info("ammo=" + d.ammoBox().supply().units() + "/" + d.ammoBox().supply().capacity()
                            + " at=" + def.ammoBox() + " yaw=" + def.ammoBoxYaw());
                    Player p = ctx.player();
                    if (p != null) {
                        var l = p.getLocation();
                        float yaw = Math.floorMod(Math.round((l.getYaw() + 180) / 90f), 4) * 90f;
                        ctx.info("To move it here (the front will face behind you), put under objectives: in " + def.id()
                                + "/map.yml, then maps reload and maps select:");
                        ctx.info("  ammo-box: { at: [" + l.getBlockX() + ", " + l.getBlockY() + ", "
                                + l.getBlockZ() + "], yaw: " + yaw + " }");
                    }
                })
                .build();
    }

    /** The match/world diagnostics shared by match status and debug status. */
    public static void statusLines(dev.laststand.command.CommandContext ctx, CommandDeps d) {
        Match m = d.game().match();
        ctx.send(Component.text()
                .append(CommandMessages.field("phase", String.valueOf(m.phase())))
                .append(Component.space())
                .append(CommandMessages.field("night", String.valueOf(m.night())))
                .append(Component.space())
                .append(CommandMessages.field("shop", String.valueOf(m.shop())))
                .build());
        ctx.send(Component.text()
                .append(CommandMessages.field("map", d.arena().definition().id()))
                .append(Component.space())
                .append(CommandMessages.field("world", d.arena().world().getName()))
                .build());
        ctx.send(Component.text()
                .append(CommandMessages.field("placed", String.valueOf(d.arena().placed().size())))
                .append(Component.space())
                .append(CommandMessages.field("zombies", String.valueOf(d.zombies().alive().size())))
                .build());
        for (org.bukkit.entity.Zombie z : d.zombies().alive()) {
            ctx.info(String.format(Locale.ROOT, "%s %.1f %.1f %.1f",
                    z.getName(), z.getX(), z.getY(), z.getZ()));
        }
    }
}
