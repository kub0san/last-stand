package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** /laststand arena management commands. */
public final class ArenaCommands {
    private ArenaCommands() {}

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("arena")
                .description("Manage the arena environment")
                .permission(CommandPermission.ADMIN)
                .child(reset(d))
                .build();
    }

    private static CommandNode reset(CommandDeps d) {
        return CommandNode.builder("reset")
                .description("Remove zombies and placed blocks")
                .lobbyOnly(true)
                .handler(ctx -> {
                    d.zombies().clear();
                    d.arena().removePlaced();
                    sweepEntities(d);
                    ctx.success("Reset done");
                })
                .build();
    }

    /** Removes leftover temporary entities inside the arena bounds, players excluded. */
    private static void sweepEntities(CommandDeps d) {
        var b = d.arena().rules().arena();
        var box = new BoundingBox(b.min().x(), b.min().y(), b.min().z(), b.max().x() + 1, b.max().y() + 1, b.max().z() + 1);
        for (var e : d.arena().world().getNearbyEntities(box)) {
            if (e instanceof Player) continue;
            if (e instanceof org.bukkit.entity.Item || e instanceof org.bukkit.entity.ExperienceOrb
                    || e instanceof org.bukkit.entity.Projectile || e instanceof org.bukkit.entity.TNTPrimed
                    || e instanceof org.bukkit.entity.FallingBlock || e instanceof org.bukkit.entity.AreaEffectCloud
                    || e instanceof org.bukkit.entity.EvokerFangs) e.remove();
        }
    }
}
