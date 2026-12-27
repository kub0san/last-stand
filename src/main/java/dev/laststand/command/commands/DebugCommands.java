package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.game.ShopCatalogue;
import dev.laststand.zombie.ZombieType;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** /laststand debug (alias /laststand test) diagnostics and deterministic test hooks. */
public final class DebugCommands {
    private DebugCommands() {}

    private static final List<String> WEAPONS =
            List.of("m9", "m1911", "skorpion", "grenade_launcher", "m203", "flamethrower");
    private static final List<String> MODIFIERS = List.of("none", "fog", "swarm", "climbers", "roll");

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("debug")
                .alias("test")
                .description("Diagnostics and deterministic test hooks")
                .permission(CommandPermission.ADMIN)
                .child(status(d))
                .child(ammobox(d))
                .child(item(d))
                .child(zombie(d))
                .child(map(d))
                .child(night(d))
                .child(shop(d))
                .child(modifier(d))
                .child(reset(d))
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

    private static CommandNode item(CommandDeps d) {
        return CommandNode.builder("item")
                .description("Give a weapon with optional ammo (player name needed from console)")
                .arg("weapon", ArgumentTypes.choices(WEAPONS))
                .arg("ammo", ArgumentTypes.integer(0, 9999, List.of("0", "30", "120", "999")), false)
                .arg("player", new dev.laststand.command.argument.ArgumentType<String>() {
                    @Override
                    public String parse(dev.laststand.command.CommandContext context, String raw) {
                        String value = raw.trim();
                        if (value.isEmpty()) {
                            throw new dev.laststand.command.argument.ArgumentParseException(
                                    CommandMessages.error("Missing player name"), context.usage());
                        }
                        return value;
                    }

                    @Override
                    public List<String> suggest(dev.laststand.command.CommandContext context, String prefix) {
                        return List.of();
                    }
                }, false)
                .handler(ctx -> {
                    Player p = ctx.player();
                    if (ctx.args().has("player")) {
                        p = d.plugin().getServer().getPlayerExact(ctx.args().getString("player"));
                        if (p == null) {
                            ctx.error("Player not online: " + ctx.args().getString("player"));
                            return;
                        }
                    } else if (p == null) {
                        ctx.error("Specify an online player when running from console");
                        return;
                    }
                    String weapon = ctx.args().getString("weapon");
                    Integer ammo = ctx.args().has("ammo") ? ctx.args().getInt("ammo") : null;
                    String result = d.game().debugGiveItem(p, weapon, ammo);
                    if (result.startsWith("Gave ")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode zombie(CommandDeps d) {
        return CommandNode.builder("zombie")
                .description("Spawn zombies of a chosen type")
                .arg("type", ArgumentTypes.enumType(ZombieType.class))
                .arg("count", ArgumentTypes.integer(1, 50, List.of("1", "5", "10", "25", "50")), false)
                .handler(ctx -> {
                    ZombieType type = ctx.args().getEnum("type");
                    int count = ctx.args().has("count") ? ctx.args().getInt("count") : 1;
                    int spawned = 0;
                    for (int i = 0; i < count; i++) {
                        if (d.zombies().spawn(type, 1)) spawned++;
                    }
                    if (spawned == 0) {
                        ctx.error("No " + type + " spawned (no eligible spawn group or surface)");
                    } else {
                        ctx.success("Spawned " + spawned + " " + type);
                    }
                })
                .build();
    }

    private static CommandNode map(CommandDeps d) {
        return CommandNode.builder("map")
                .description("Activate another map")
                .arg("id", ArgumentTypes.mapId())
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    if (d.maps().get(id) == null) {
                        ctx.error("Unknown map: " + id);
                        return;
                    }
                    if (id.equals(d.maps().activeId())) {
                        ctx.info("Map already active: " + id);
                        return;
                    }
                    String result = d.lifecycle().activate(id);
                    if (MapCommands.isSelectSuccess(result)) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode night(CommandDeps d) {
        return CommandNode.builder("night")
                .description("Force a night or toggle between day and night")
                .arg("n", ArgumentTypes.integer(1, 99, List.of("1", "2", "3", "5", "10")), false)
                .handler(ctx -> {
                    Integer requested = ctx.args().has("n") ? ctx.args().getInt("n") : null;
                    String result = d.game().debugNight(requested);
                    if (result.startsWith("Night ") || result.startsWith("Day ") || result.equals("Match won")) {
                        ctx.success(result);
                    } else {
                        ctx.error(result);
                    }
                })
                .build();
    }

    private static CommandNode shop(CommandDeps d) {
        List<String> ids = ShopCatalogue.all().stream().map(item -> item.id()).toList();
        return CommandNode.builder("shop")
                .description("Simulate a shop purchase")
                .arg("item", ArgumentTypes.choices(ids))
                .handler(ctx -> {
                    String result = d.game().debugShop(ctx.args().getString("item"));
                    if (result.startsWith("Simulated purchase:")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode modifier(CommandDeps d) {
        return CommandNode.builder("modifier")
                .description("Force tonight's modifier, or roll it like a normal night")
                .arg("type", ArgumentTypes.choices(MODIFIERS))
                .handler(ctx -> {
                    String choice = ctx.args().getString("type");
                    String result = "roll".equals(choice)
                            ? d.game().debugRollModifier()
                            : d.game().forceModifier(Modifier.valueOf(choice.toUpperCase(Locale.ROOT)));
                    if (result.startsWith("Tonight:")) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode reset(CommandDeps d) {
        return CommandNode.builder("reset")
                .description("Stop the match and clear zombies, placed blocks and utilities")
                .handler(ctx -> ctx.success(d.game().debugReset()))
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
