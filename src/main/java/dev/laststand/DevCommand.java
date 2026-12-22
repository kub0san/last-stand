package dev.laststand;

import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.BuildRules.Verdict;
import dev.laststand.core.Match;
import dev.laststand.game.Game;
import java.util.Set;
import org.bukkit.entity.Player;
import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** Development tools; everything works from the console. */
final class DevCommand implements CommandExecutor {
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final Game game;

    DevCommand(Arena arena, ZombieSpawner zombies, Game game) {
        this.game = game;
        this.arena = arena;
        this.zombies = zombies;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!Set.of("join", "leave").contains(sub) && !sender.hasPermission("laststand.admin")) {
            sender.sendMessage("No permission");
            return true;
        }
        if (Set.of("testmap", "reset").contains(sub) && game.match().phase() != Match.Phase.LOBBY) {
            sender.sendMessage("Stop the match first");
            return true;
        }
        try {
            switch (sub) {
                case "join", "leave" -> {
                    if (!(sender instanceof Player player)) sender.sendMessage("Players only");
                    else {
                        boolean ok = sub.equals("join") ? game.join(player) : game.leave(player);
                        sender.sendMessage(ok ? "Done: " + sub : "Nothing to do");
                    }
                }
                case "start" -> sender.sendMessage(game.start(args.length > 1 && args[1].equalsIgnoreCase("dry")));
                case "stop" -> game.stop();
                case "skip" -> game.match().skipDay();
                case "testmap" -> {
                    testMap();
                    sender.sendMessage("Test map built");
                }
                case "wall" -> { // /laststand wall <z> <height> [material]
                    int z = Integer.parseInt(args[1]);
                    int height = Integer.parseInt(args[2]);
                    Material m = args.length > 3 ? Material.valueOf(args[3].toUpperCase(Locale.ROOT))
                            : Material.OAK_PLANKS;
                    sender.sendMessage("Placed " + wall(z, height, m) + " blocks");
                }
                case "spawn" -> {
                    ZombieType type = ZombieType.valueOf(args[1].toUpperCase(Locale.ROOT));
                    int count = args.length > 2 ? Math.clamp(Integer.parseInt(args[2]), 1, 50) : 1;
                    for (int i = 0; i < count; i++) zombies.spawn(type, 1);
                    sender.sendMessage("Spawned " + count + " " + type);
                }
                case "status" -> {
                    var m = game.match();
                    sender.sendMessage("phase=" + m.phase() + " night=" + m.night() + " shop=" + m.shop());
                    sender.sendMessage("placed=" + arena.placed().size() + " zombies=" + zombies.alive().size());
                    zombies.alive().forEach(z -> sender.sendMessage(String.format(Locale.ROOT, "%s %.1f %.1f %.1f",
                            z.getName(), z.getX(), z.getY(), z.getZ())));
                }
                case "clear" -> zombies.clear();
                case "reset" -> {
                    zombies.clear();
                    arena.removePlaced();
                }
                default -> { return false; }
            }
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            return false;
        }
        return true;
    }

    /** A wall across the whole arena, tracked as if players had built it. */
    private int wall(int z, int height, Material material) {
        var bounds = arena.rules().arena();
        int count = 0;
        for (int x = bounds.min().x(); x <= bounds.max().x(); x++) {
            for (int y = bounds.min().y(); y < bounds.min().y() + height; y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (arena.rules().check(p, material.name()) != Verdict.OK) continue;
                arena.block(p).setType(material);
                arena.placed().add(p);
                count++;
            }
        }
        return count;
    }

    /** Flat floor with a barrier border, matching the default config. Overwrites blocks. */
    private void testMap() {
        zombies.clear();
        arena.removePlaced();
        var b = arena.rules().arena();
        int floor = b.min().y() - 1;
        for (int x = b.min().x() - 1; x <= b.max().x() + 1; x++) {
            for (int z = b.min().z() - 1; z <= b.max().z() + 1; z++) {
                boolean edge = x < b.min().x() || x > b.max().x() || z < b.min().z() || z > b.max().z();
                arena.world().getBlockAt(x, floor, z).setType(Material.SMOOTH_STONE);
                for (int y = b.min().y(); y <= b.max().y(); y++) {
                    arena.world().getBlockAt(x, y, z).setType(edge ? Material.BARRIER : Material.AIR);
                }
            }
        }
        arena.core().getBlock().setType(Material.EMERALD_BLOCK);
    }
}
