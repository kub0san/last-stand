package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.core.Match;
import dev.laststand.game.PerkProfile;
import org.bukkit.entity.Player;

/** /laststand player commands: join, leave, ready, advancements. */
public final class PlayerCommands {
    private PlayerCommands() {}

    public static CommandNode join(CommandDeps d) {
        return CommandNode.builder("join")
                .description("Join the match")
                .playerOnly(true)
                .handler(ctx -> {
                    Player p = ctx.requirePlayer();
                    String refusal = d.game().join(p);
                    if (refusal == null) ctx.success("Done: join");
                    else ctx.error(refusal);
                })
                .build();
    }

    public static CommandNode leave(CommandDeps d) {
        return CommandNode.builder("leave")
                .description("Leave the match")
                .playerOnly(true)
                .handler(ctx -> {
                    Player p = ctx.requirePlayer();
                    boolean ok = d.game().leave(p);
                    if (ok) ctx.success("Done: leave");
                    else ctx.error("Nothing to do");
                })
                .build();
    }

    public static CommandNode ready(CommandDeps d) {
        return CommandNode.builder("ready")
                .description("Toggle ready to skip the rest of the day")
                .playerOnly(true)
                .handler(ctx -> {
                    Player p = ctx.requirePlayer();
                    String result = d.game().ready(p);
                    if (result.startsWith("Ready ")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    public static CommandNode advancements(CommandDeps d) {
        return CommandNode.builder("advancements")
                .description("Open your advancement progress")
                .playerOnly(true)
                .handler(ctx -> {
                    Player p = ctx.requirePlayer();
                    d.game().openAdvancements(p);
                })
                .build();
    }

    public static CommandNode perk(CommandDeps d) {
        return CommandNode.builder("perk")
                .description("Open the perk selection menu (lobby only)")
                .playerOnly(true)
                .handler(ctx -> {
                    Player p = ctx.requirePlayer();
                    if (d.game().match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
                        ctx.error("Perks can only be selected in the lobby");
                        return;
                    }
                    PerkProfile profile = d.game().profiles().loadPerks(p.getUniqueId());
                    d.game().openPerkMenu(p, profile);
                })
                .build();
    }
}
