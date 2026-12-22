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
        if (!Set.of("join", "leave", "ready").contains(sub) && !sender.hasPermission("laststand.admin")) {
            sender.sendMessage("No permission");
            return true;
        }
        if (Set.of("testmap", "firstmap", "subwaymap", "reset").contains(sub) && game.match().phase() != Match.Phase.LOBBY) {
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
                case "ready" -> {
                    if (!(sender instanceof Player player)) sender.sendMessage("Players only");
                    else sender.sendMessage(game.ready(player));
                }
                case "start" -> sender.sendMessage(game.start(args.length > 1 && args[1].equalsIgnoreCase("dry")));
                case "stop" -> game.stop();
                case "skip" -> game.match().skipDay();
                case "testmap" -> {
                    testMap();
                    sender.sendMessage("Test map built");
                }
                case "firstmap" -> {
                    firstMap();
                    sender.sendMessage("First map built");
                }
                case "subwaymap" -> {
                    subwayMap();
                    sender.sendMessage("Subway map built");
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

    /** A first arena on the testmap base: dressed floors, shop hall, spawn-to-core lane, cover and a back platform. */
    private void firstMap() {
        testMap();
        var b = arena.rules().arena();
        int y = b.min().y();

        // Floor dressing: north approach, central plaza, side trails and back court.
        fill(-2, y - 1, -22, 2, y - 1, -6, Material.STONE_BRICKS);
        fill(-3, y - 1, -22, -3, y - 1, -6, Material.MOSSY_COBBLESTONE);
        fill(3, y - 1, -22, 3, y - 1, -6, Material.MOSSY_COBBLESTONE);
        fill(-8, y - 1, -8, 8, y - 1, 8, Material.STONE_BRICKS);
        fill(-6, y - 1, -6, 6, y - 1, 6, Material.SMOOTH_STONE);
        fill(-8, y - 1, 6, -5, y - 1, 8, Material.MOSSY_COBBLESTONE);
        fill(5, y - 1, -8, 8, y - 1, -5, Material.MOSSY_COBBLESTONE);
        fill(-14, y - 1, -10, -8, y - 1, -8, Material.COBBLESTONE);
        fill(8, y - 1, -10, 14, y - 1, -8, Material.COBBLESTONE);
        fill(-6, y - 1, 6, 6, y - 1, 9, Material.OAK_PLANKS);

        // Shop hall: stone-brick walls one block outside the shop no-build, gate facing the north spawn.
        fill(-5, y, -5, -5, y + 2, 5, Material.STONE_BRICKS);
        fill(5, y, -5, 5, y + 2, 5, Material.STONE_BRICKS);
        fill(-5, y, 5, 5, y + 2, 5, Material.STONE_BRICKS);
        fill(-5, y, -5, -3, y + 2, -5, Material.STONE_BRICKS);
        fill(3, y, -5, 5, y + 2, -5, Material.STONE_BRICKS);
        fill(-2, y + 2, -5, 2, y + 2, -5, Material.OAK_PLANKS); // gate lintel
        // Window slits on both side walls.
        fill(-5, y + 1, -2, -5, y + 1, 2, Material.AIR);
        fill(5, y + 1, -2, 5, y + 1, 2, Material.AIR);
        // Weathering and corner posts.
        fill(-5, y, -5, -5, y, 5, Material.MOSSY_COBBLESTONE);
        fill(5, y, -2, 5, y, 3, Material.MOSSY_COBBLESTONE);
        fill(-5, y, -5, -5, y + 2, -5, Material.OAK_LOG);
        fill(5, y, -5, 5, y + 2, -5, Material.OAK_LOG);
        fill(-5, y, 5, -5, y + 2, 5, Material.OAK_LOG);
        fill(5, y, 5, 5, y + 2, 5, Material.OAK_LOG);
        // Roof trim ring (the shop interior stays open to the sky by no-build).
        fill(-5, y + 3, -5, 5, y + 3, -5, Material.SMOOTH_STONE_SLAB);
        fill(-5, y + 3, 5, 5, y + 3, 5, Material.SMOOTH_STONE_SLAB);
        fill(-5, y + 3, -5, -5, y + 3, 5, Material.SMOOTH_STONE_SLAB);
        fill(5, y + 3, -5, 5, y + 3, 5, Material.SMOOTH_STONE_SLAB);

        // Lantern posts lining the main lane.
        for (int z = -20; z <= -8; z += 6) {
            fill(-4, y, z, -4, y + 1, z, Material.OAK_FENCE);
            fill(4, y, z, 4, y + 1, z, Material.OAK_FENCE);
            fill(-4, y + 2, z, -4, y + 2, z, Material.LANTERN);
            fill(4, y + 2, z, 4, y + 2, z, Material.LANTERN);
        }

        // Low barricades either side of the lane, leaving the central sight line clear.
        fill(-11, y, -16, -6, y + 1, -16, Material.OAK_PLANKS);
        fill(6, y, -16, 11, y + 1, -16, Material.OAK_PLANKS);
        fill(-7, y, -18, -7, y + 2, -18, Material.OAK_FENCE);
        fill(7, y, -18, 7, y + 2, -18, Material.OAK_FENCE);

        // Ruined pillars and rocky mounds for flank cover.
        fill(-12, y, -8, -12, y + 2, -8, Material.MOSSY_COBBLESTONE);
        fill(12, y, -8, 12, y + 2, -8, Material.MOSSY_COBBLESTONE);
        fill(-12, y + 3, -8, -12, y + 3, -8, Material.LANTERN);
        fill(12, y + 3, -8, 12, y + 3, -8, Material.LANTERN);
        fill(-18, y, -24, -15, y + 1, -21, Material.COBBLESTONE);
        fill(15, y, -24, 18, y + 1, -21, Material.COBBLESTONE);
        fill(-18, y + 2, -23, -17, y + 2, -22, Material.MOSSY_COBBLESTONE);
        fill(17, y + 2, -23, 18, y + 2, -22, Material.MOSSY_COBBLESTONE);

        // Side ruins opening flank routes around the shop.
        fill(-16, y, -6, -14, y, -2, Material.COBBLESTONE);
        fill(-16, y, -6, -16, y + 1, -4, Material.MOSSY_COBBLESTONE);
        fill(14, y, -6, 16, y, -2, Material.COBBLESTONE);
        fill(16, y, -6, 16, y + 1, -4, Material.MOSSY_COBBLESTONE);

        // Supply crates beside the shop.
        fill(-8, y, -2, -7, y + 1, -1, Material.OAK_PLANKS);
        fill(7, y, 1, 8, y + 1, 2, Material.OAK_PLANKS);

        // Raised back platform as a last line of defence, with a slab step.
        fill(-5, y, 7, 5, y, 8, Material.STONE_BRICKS);
        fill(-3, y, 6, 3, y, 6, Material.OAK_SLAB);
    }

    /** Subway station: sunken track trench, side platforms, a station house around the core, tunnel mouths and a catwalk. */
    private void subwayMap() {
        testMap();
        var b = arena.rules().arena();
        int y = b.min().y();  // walk level above the floor
        int f = y - 1;       // floor layer (y=99)

        // Track trench down the centre, north of the shop.
        fill(-3, f, -28, 3, f, -6, Material.STONE_BRICKS);
        fill(-2, f, -28, 2, f, -6, Material.GRAVEL);
        fill(-1, f, -22, -1, f, -6, Material.POLISHED_BLACKSTONE);
        fill(1, f, -22, 1, f, -6, Material.POLISHED_BLACKSTONE);
        for (int z = -21; z <= -7; z += 3) fill(-2, f, z, 2, f, z, Material.OAK_PLANKS); // sleepers
        fill(-3, f, -22, -3, f, -6, Material.STONE_BRICK_SLAB);
        fill(3, f, -22, 3, f, -6, Material.STONE_BRICK_SLAB);
        // Portal frame where the spawn clearing ends.
        fill(-4, y, -22, -4, y + 5, -22, Material.DEEPSLATE_TILES);
        fill(4, y, -22, 4, y + 5, -22, Material.DEEPSLATE_TILES);
        fill(-4, y + 5, -22, 4, y + 5, -22, Material.STONE_BRICKS);

        // Elevated platforms either side of the trench.
        fill(-14, y, -28, -4, y, -6, Material.POLISHED_ANDESITE);
        fill(4, y, -28, 14, y, -6, Material.POLISHED_ANDESITE);
        fill(-12, y, -24, -6, y, -8, Material.SMOOTH_STONE);
        fill(6, y, -24, 12, y, -8, Material.SMOOTH_STONE);
        fill(-4, y, -28, -4, y, -6, Material.YELLOW_CONCRETE);
        fill(4, y, -28, 4, y, -6, Material.YELLOW_CONCRETE);
        for (int z : new int[] {-20, -10}) { // stair gaps down to the trench
            fill(-5, y, z, -4, y, z + 1, Material.AIR);
            fill(4, y, z, 5, y, z + 1, Material.AIR);
        }
        for (int z = -22; z <= -8; z += 7) { // platform lamps
            fill(-6, y + 1, z, -6, y + 1, z, Material.OAK_FENCE);
            fill(6, y + 1, z, 6, y + 1, z, Material.OAK_FENCE);
            fill(-6, y + 2, z, -6, y + 2, z, Material.LANTERN);
            fill(6, y + 2, z, 6, y + 2, z, Material.LANTERN);
        }
        // Embedded platform lights so the concourse is not pitch dark.
        for (int x : new int[] {-8, 8}) {
            for (int z : new int[] {-24, -16, -8}) fill(x, y, z, x, y, z, Material.SEA_LANTERN);
        }
        // Platform columns with lanterns, benches and sparse props.
        for (int z : new int[] {-24, -16, -8}) {
            fill(-13, y, z, -13, y + 2, z, Material.STONE_BRICKS);
            fill(13, y, z, 13, y + 2, z, Material.STONE_BRICKS);
            fill(-13, y + 3, z, -13, y + 3, z, Material.LANTERN);
            fill(13, y + 3, z, 13, y + 3, z, Material.LANTERN);
        }
        fill(-11, y, -19, -11, y, -19, Material.OAK_FENCE);
        fill(-9, y, -19, -9, y, -19, Material.OAK_FENCE);
        fill(-11, y + 1, -19, -9, y + 1, -19, Material.OAK_SLAB);
        fill(9, y, -19, 9, y, -19, Material.OAK_FENCE);
        fill(11, y, -19, 11, y, -19, Material.OAK_FENCE);
        fill(9, y + 1, -19, 11, y + 1, -19, Material.OAK_SLAB);
        fill(-13, y, -12, -13, y, -12, Material.BARREL);
        fill(13, y, -12, 13, y, -12, Material.BARREL);
        fill(-14, y, -22, -14, y, -22, Material.CAULDRON);
        fill(14, y, -22, 14, y, -22, Material.CAULDRON);

        // North wall with three tunnel mouths (the centre is the spawn clearing).
        fill(-19, y, -29, 19, y + 2, -29, Material.DEEPSLATE_TILES);
        fill(-19, y + 3, -29, 19, y + 6, -29, Material.STONE_BRICKS);
        fill(-10, y, -29, -6, y + 3, -29, Material.AIR);
        fill(6, y, -29, 10, y + 3, -29, Material.AIR);
        fill(-10, y, -30, -6, y + 3, -30, Material.DEEPSLATE_TILES);
        fill(6, y, -30, 10, y + 3, -30, Material.DEEPSLATE_TILES);
        fill(-11, y, -29, -11, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(-5, y, -29, -5, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(5, y, -29, 5, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(11, y, -29, 11, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(-11, y + 4, -29, -5, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(5, y + 4, -29, 11, y + 4, -29, Material.DEEPSLATE_TILES);
        fill(-16, y, -29, -14, y + 1, -29, Material.MOSSY_COBBLESTONE);
        fill(14, y, -29, 16, y + 1, -29, Material.MOSSY_COBBLESTONE);
        fill(-9, y + 2, -29, -9, y + 2, -29, Material.COBWEB);
        fill(9, y + 2, -29, 9, y + 2, -29, Material.COBWEB);
        // Centre mouth: the spawn no-build keeps z=-29 open, so back it at z=-30 and frame the sides.
        fill(-3, y, -30, 3, y + 3, -30, Material.DEEPSLATE_TILES);
        fill(-3, y + 4, -30, 3, y + 6, -30, Material.STONE_BRICKS);
        fill(-2, y, -30, 2, y + 2, -30, Material.BLACKSTONE);
        fill(0, y + 2, -30, 0, y + 2, -30, Material.LANTERN);
        fill(-4, y, -29, -4, y + 4, -29, Material.DEEPSLATE_BRICKS);
        fill(4, y, -29, 4, y + 4, -29, Material.DEEPSLATE_BRICKS);
        // Low rail along the outer platform ends, leaving the tunnel mouths open.
        fill(-14, y, -28, -11, y, -28, Material.OAK_FENCE);
        fill(11, y, -28, 14, y, -28, Material.OAK_FENCE);
        // Mouth barricades: intentional rubble piles instead of lone columns.
        fill(-9, y, -28, -7, y, -28, Material.COBBLESTONE);
        fill(-9, y + 1, -28, -8, y + 1, -28, Material.COBBLESTONE_WALL);
        fill(7, y, -28, 9, y, -28, Material.COBBLESTONE);
        fill(8, y + 1, -28, 9, y + 1, -28, Material.COBBLESTONE_WALL);
        fill(-8, y + 2, -28, -8, y + 2, -28, Material.LANTERN);
        fill(8, y + 2, -28, 8, y + 2, -28, Material.LANTERN);

        // Station house wrapping the core no-build, gated face to the platforms.
        fill(-5, y, -5, -5, y + 2, 5, Material.STONE_BRICKS);
        fill(5, y, -5, 5, y + 2, 5, Material.STONE_BRICKS);
        fill(-5, y, 5, 5, y + 2, 5, Material.STONE_BRICKS);
        fill(-5, y, -5, -3, y + 2, -5, Material.STONE_BRICKS);
        fill(3, y, -5, 5, y + 2, -5, Material.STONE_BRICKS);
        fill(-2, y + 2, -5, 2, y + 2, -5, Material.OAK_PLANKS); // gate lintel
        fill(-5, y + 1, -2, -5, y + 1, 2, Material.AIR);        // window slits
        fill(5, y + 1, -2, 5, y + 1, 2, Material.AIR);
        fill(-5, y, -5, -5, y, 5, Material.MOSSY_COBBLESTONE);  // weathering
        fill(5, y, -3, 5, y, 1, Material.COBBLESTONE);
        fill(-5, y + 3, -5, -5, y + 3, -5, Material.LANTERN);
        fill(5, y + 3, -5, 5, y + 3, -5, Material.LANTERN);
        fill(-5, y + 3, 5, -5, y + 3, 5, Material.LANTERN);
        fill(5, y + 3, 5, 5, y + 3, 5, Material.LANTERN);
        // Canopy ring and corner posts, all outside the no-build box.
        fill(-7, y + 4, -6, 7, y + 4, -6, Material.SMOOTH_STONE_SLAB);
        fill(-7, y + 4, 6, 7, y + 4, 6, Material.SMOOTH_STONE_SLAB);
        fill(-7, y + 4, -6, -7, y + 4, 6, Material.SMOOTH_STONE_SLAB);
        fill(7, y + 4, -6, 7, y + 4, 6, Material.SMOOTH_STONE_SLAB);
        fill(-7, y, -6, -7, y + 3, -6, Material.OAK_LOG);
        fill(7, y, -6, 7, y + 3, -6, Material.OAK_LOG);
        fill(-7, y, 6, -7, y + 3, 6, Material.OAK_LOG);
        fill(7, y, 6, 7, y + 3, 6, Material.OAK_LOG);
        // Props: counter, crates, sandbag line.
        fill(-4, y, 6, 4, y, 6, Material.OAK_SLAB);
        fill(-6, y, 2, -6, y + 1, 3, Material.BARREL);
        fill(6, y, 1, 6, y + 1, 2, Material.BARREL);
        fill(-7, y, -6, -5, y, -6, Material.COBBLESTONE_WALL);
        fill(5, y, -6, 7, y, -6, Material.COBBLESTONE_WALL);

        // Abandoned train car on the centre track.
        fill(-2, y, -16, 2, y + 2, -16, Material.GRAY_CONCRETE);
        fill(-2, y, -10, 2, y + 2, -10, Material.GRAY_CONCRETE);
        fill(-2, y, -15, -2, y + 2, -11, Material.GRAY_CONCRETE);
        fill(2, y, -15, 2, y + 2, -11, Material.GRAY_CONCRETE);
        fill(-2, y, -15, -2, y, -11, Material.BLACK_CONCRETE);   // underframe skirt
        fill(2, y, -15, 2, y, -11, Material.BLACK_CONCRETE);
        fill(-2, y + 2, -15, -2, y + 2, -11, Material.RED_CONCRETE); // belt line high on the body
        fill(2, y + 2, -15, 2, y + 2, -11, Material.RED_CONCRETE);
        fill(-2, y + 1, -14, -2, y + 1, -12, Material.GRAY_STAINED_GLASS_PANE); // windows
        fill(2, y + 1, -14, 2, y + 1, -12, Material.GRAY_STAINED_GLASS_PANE);
        fill(-1, y, -10, 1, y + 1, -10, Material.AIR);      // door
        fill(-2, y + 3, -16, 2, y + 3, -10, Material.OAK_SLAB);
        fill(-1, y + 4, -16, 1, y + 4, -10, Material.OAK_SLAB); // stepped roof
        fill(-2, y, -16, -2, y + 2, -16, Material.IRON_BLOCK);
        fill(2, y, -16, 2, y + 2, -16, Material.IRON_BLOCK);
        fill(0, y, -17, 0, y, -17, Material.OAK_FENCE);     // coupler

        // Stairs up to a catwalk over the right platform.
        fill(12, y, -8, 13, y + 1, -8, Material.OAK_PLANKS);
        fill(12, y + 2, -8, 13, y + 2, -8, Material.OAK_STAIRS);
        fill(12, y, -7, 13, y + 2, -7, Material.OAK_PLANKS);
        fill(12, y + 3, -7, 13, y + 3, -7, Material.OAK_STAIRS);
        fill(10, y + 3, -6, 14, y + 3, 3, Material.OAK_PLANKS);
        fill(14, y + 4, -6, 14, y + 4, 3, Material.OAK_FENCE);
        fill(10, y + 4, -6, 10, y + 4, -6, Material.OAK_FENCE);
        fill(10, y + 4, 3, 10, y + 4, 3, Material.OAK_FENCE);
        fill(14, y + 4, 1, 14, y + 4, 1, Material.LANTERN);
        fill(12, y + 4, -3, 12, y + 4, -3, Material.LANTERN);
        fill(10, y, 3, 10, y + 2, 3, Material.OAK_FENCE);
        fill(14, y, 3, 14, y + 2, 3, Material.OAK_FENCE);
        fill(14, y, -5, 14, y + 2, -5, Material.OAK_FENCE);
        // Sturdy log supports under the catwalk.
        fill(10, y, -5, 10, y + 2, -5, Material.OAK_LOG);
        fill(10, y, 3, 10, y + 2, 3, Material.OAK_LOG);
        fill(14, y, -5, 14, y + 2, -5, Material.OAK_LOG);
        fill(14, y, 3, 14, y + 2, 3, Material.OAK_LOG);
        fill(12, y, -1, 12, y + 2, -1, Material.OAK_LOG);
        // Railings on the open edges, leaving the stair entry clear.
        fill(10, y + 4, -5, 10, y + 4, 2, Material.OAK_FENCE);
        fill(10, y + 4, -6, 11, y + 4, -6, Material.OAK_FENCE);
        fill(10, y + 4, 3, 14, y + 4, 3, Material.OAK_FENCE);

        // Flank maintenance rooms with broken walls.
        fill(-19, y, -14, -19, y + 2, -8, Material.COBBLESTONE);
        fill(-19, y, -14, -15, y + 2, -14, Material.COBBLESTONE);
        fill(-19, y, -8, -15, y + 2, -8, Material.COBBLESTONE);
        fill(-15, y, -14, -15, y + 2, -13, Material.MOSSY_COBBLESTONE);
        fill(-15, y, -9, -15, y + 2, -8, Material.MOSSY_COBBLESTONE);
        fill(-18, y + 3, -13, -16, y + 3, -9, Material.STONE_BRICK_SLAB);
        fill(-18, y, -13, -18, y + 1, -13, Material.BARREL);
        fill(-17, y + 2, -9, -17, y + 2, -9, Material.LANTERN);
        fill(-18, y + 2, -14, -18, y + 2, -14, Material.COBWEB);
        fill(19, y, -14, 19, y + 2, -8, Material.COBBLESTONE);
        fill(19, y, -14, 15, y + 2, -14, Material.COBBLESTONE);
        fill(19, y, -8, 15, y + 2, -8, Material.COBBLESTONE);
        fill(15, y, -14, 15, y + 2, -13, Material.MOSSY_COBBLESTONE);
        fill(15, y, -9, 15, y + 2, -8, Material.MOSSY_COBBLESTONE);
        fill(16, y + 3, -13, 18, y + 3, -9, Material.STONE_BRICK_SLAB);
        fill(18, y, -13, 18, y + 1, -13, Material.BARREL);
        fill(17, y + 2, -9, 17, y + 2, -9, Material.LANTERN);
        fill(18, y + 2, -14, 18, y + 2, -14, Material.COBWEB);

        // Plaza pillars for cover and verticality.
        fill(-10, y, -5, -10, y + 2, -5, Material.STONE_BRICKS);
        fill(10, y, -5, 10, y + 2, -5, Material.STONE_BRICKS);
        fill(-10, y + 3, -5, -10, y + 3, -5, Material.LANTERN);
        fill(10, y + 3, -5, 10, y + 3, -5, Material.LANTERN);

        // Re-seat the portal pillar bases that the yellow warning line overwrote.
        fill(-4, f, -22, -4, y, -22, Material.POLISHED_DEEPSLATE);
        fill(4, f, -22, 4, y, -22, Material.POLISHED_DEEPSLATE);
        fill(-4, y + 6, -22, -4, y + 6, -22, Material.LANTERN);
        fill(4, y + 6, -22, 4, y + 6, -22, Material.LANTERN);
        // Lanterns set into the trench-edge line at safe z.
        fill(-4, y, -24, -4, y, -24, Material.LANTERN);
        fill(4, y, -24, 4, y, -24, Material.LANTERN);
        fill(-4, y, -16, -4, y, -16, Material.LANTERN);
        fill(4, y, -16, 4, y, -16, Material.LANTERN);
    }

    /** Places map blocks, skipping any position inside a no-build zone. */
    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (arena.rules().noBuild().stream().anyMatch(c -> c.contains(p))) continue;
                    arena.world().getBlockAt(x, y, z).setType(material);
                }
            }
        }
    }
}
