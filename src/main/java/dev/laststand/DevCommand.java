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
        fill(-6, y, -6, -6, y + 2, 6, Material.STONE_BRICKS);
        fill(6, y, -6, 6, y + 2, 6, Material.STONE_BRICKS);
        fill(-6, y, 6, 6, y + 2, 6, Material.STONE_BRICKS);
        fill(-6, y, -6, -4, y + 2, -6, Material.STONE_BRICKS);
        fill(4, y, -6, 6, y + 2, -6, Material.STONE_BRICKS);
        fill(-3, y + 2, -6, 3, y + 2, -6, Material.OAK_PLANKS); // gate lintel
        // Window slits on both side walls.
        fill(-6, y + 1, -2, -6, y + 1, 2, Material.AIR);
        fill(6, y + 1, -2, 6, y + 1, 2, Material.AIR);
        // Weathering and corner posts.
        fill(-6, y, -6, -6, y, 6, Material.MOSSY_COBBLESTONE);
        fill(6, y, -2, 6, y, 3, Material.MOSSY_COBBLESTONE);
        fill(-6, y, -6, -6, y + 2, -6, Material.OAK_LOG);
        fill(6, y, -6, 6, y + 2, -6, Material.OAK_LOG);
        fill(-6, y, 6, -6, y + 2, 6, Material.OAK_LOG);
        fill(6, y, 6, 6, y + 2, 6, Material.OAK_LOG);
        // Roof trim ring (the shop interior stays open to the sky by no-build).
        fill(-6, y + 3, -6, 6, y + 3, -6, Material.SMOOTH_STONE_SLAB);
        fill(-6, y + 3, 6, 6, y + 3, 6, Material.SMOOTH_STONE_SLAB);
        fill(-6, y + 3, -6, -6, y + 3, 6, Material.SMOOTH_STONE_SLAB);
        fill(6, y + 3, -6, 6, y + 3, 6, Material.SMOOTH_STONE_SLAB);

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

    /** Big underground subway station: track trench, side platforms, wrecked trains, station hall, side rooms and a catwalk. */
    private void subwayMap() {
        testMap();
        var b = arena.rules().arena();
        int y = arena.core().getBlockY(); // walk level, shared by the core, player spawn and platforms
        int g = y - 1;                   // ground / platform block layer
        int t = y - 5;                   // track trench bed
        int ceil = y + 12;               // tunnel ceiling
        int minX = b.min().x(), maxX = b.max().x(), minZ = b.min().z(), maxZ = b.max().z();

        // ---- Underground shell: solid mass below the walk level and a roof overhead ----
        fill(minX, b.min().y(), minZ, maxX, g, maxZ, Material.STONE_BRICKS);
        fill(minX, ceil, minZ, maxX, ceil, maxZ, Material.DEEPSLATE_TILES);
        for (int z = minZ + 6; z <= -8; z += 12) { // ceiling beams with hanging lights
            fill(minX, ceil - 1, z, maxX, ceil - 1, z, Material.DEEPSLATE_TILES);
            fill(-1, ceil - 2, z, -1, ceil - 2, z, Material.IRON_CHAIN);
            fill(-1, ceil - 3, z, -1, ceil - 3, z, Material.LANTERN);
            fill(1, ceil - 2, z, 1, ceil - 2, z, Material.IRON_CHAIN);
            fill(1, ceil - 3, z, 1, ceil - 3, z, Material.SOUL_LANTERN);
        }

        // ---- Track trench down the middle ----
        fill(-6, t, -99, 6, g, -10, Material.AIR);
        fill(-6, t, -99, 6, t, -10, Material.GRAVEL);
        fill(-6, t, -99, -5, t, -10, Material.POLISHED_ANDESITE);
        fill(5, t, -99, 6, t, -10, Material.POLISHED_ANDESITE);
        fill(-1, t, -99, 1, t, -10, Material.STONE_BRICKS); // drainage strip
        for (int z = -78; z <= -11; z += 3) fill(-3, t, z, 3, t, z, Material.OAK_SLAB); // sleepers
        fill(-2, t, -78, -2, t, -11, Material.POLISHED_BLACKSTONE); // rails
        fill(2, t, -78, 2, t, -11, Material.POLISHED_BLACKSTONE);
        fill(-7, t, -78, -7, t, -6, Material.MOSSY_STONE_BRICKS); // weathered wall base
        fill(7, t, -78, 7, t, -6, Material.MOSSY_STONE_BRICKS);
        fill(-6, t, -9, 6, g, -6, Material.AIR); // open the trench up to the hall
        for (int i = 0; i <= 4; i++) { // stairs from the track bed up to the hall
            fill(-6, t, -10 + i, 6, t + i, -10 + i, Material.STONE_BRICKS);
        }

        // ---- Side platforms ----
        fill(-30, g, -75, -7, g, -5, Material.POLISHED_ANDESITE);
        fill(7, g, -75, 30, g, -5, Material.POLISHED_ANDESITE);
        fill(-30, g, -75, -28, g, -5, Material.SMOOTH_STONE);
        fill(28, g, -75, 30, g, -5, Material.SMOOTH_STONE);
        fill(-10, g, -75, -8, g, -5, Material.SMOOTH_STONE);
        fill(8, g, -75, 10, g, -5, Material.SMOOTH_STONE);
        fill(-7, g, -75, -7, g, -5, Material.YELLOW_CONCRETE); // edge warning stripe
        fill(7, g, -75, 7, g, -5, Material.YELLOW_CONCRETE);
        for (int z : new int[]{-58, -38, -18}) { // stair openings down to the track
            fill(-7, g, z, -7, g, z + 1, Material.AIR);
            fill(-7, t, z, -7, g - 1, z + 1, Material.STONE_BRICKS);
            fill(-6, t, z, -6, g - 2, z + 1, Material.STONE_BRICKS);
            fill(-5, t, z, -5, g - 3, z + 1, Material.STONE_BRICKS);
            fill(7, g, z, 7, g, z + 1, Material.AIR);
            fill(7, t, z, 7, g - 1, z + 1, Material.STONE_BRICKS);
            fill(6, t, z, 6, g - 2, z + 1, Material.STONE_BRICKS);
            fill(5, t, z, 5, g - 3, z + 1, Material.STONE_BRICKS);
        }
        for (int z = -72; z <= -8; z += 10) { // platform pillars
            fill(-20, g + 1, z, -20, g + 4, z, Material.STONE_BRICKS);
            fill(-20, g + 5, z, -20, g + 5, z, Material.LANTERN);
            fill(20, g + 1, z, 20, g + 4, z, Material.STONE_BRICKS);
            fill(20, g + 5, z, 20, g + 5, z, Material.LANTERN);
        }
        for (int z = -70; z <= -10; z += 12) { // lights set into the platform floor
            fill(-15, g, z, -15, g, z, Material.SEA_LANTERN);
            fill(15, g, z, 15, g, z, Material.SEA_LANTERN);
        }
        for (int z : new int[]{-64, -44, -24}) { // benches
            fill(-13, g + 1, z, -13, g + 1, z, Material.OAK_FENCE);
            fill(-13, g + 1, z + 2, -13, g + 1, z + 2, Material.OAK_FENCE);
            fill(-13, g + 2, z, -13, g + 2, z + 2, Material.OAK_SLAB);
            fill(13, g + 1, z, 13, g + 1, z, Material.OAK_FENCE);
            fill(13, g + 1, z + 2, 13, g + 1, z + 2, Material.OAK_FENCE);
            fill(13, g + 2, z, 13, g + 2, z + 2, Material.OAK_SLAB);
        }
        // vending kiosks, barrels and bins
        fill(-28, g + 1, -50, -28, g + 3, -48, Material.IRON_BLOCK);
        fill(-27, g + 1, -49, -27, g + 2, -49, Material.GRAY_STAINED_GLASS_PANE);
        fill(28, g + 1, -34, 28, g + 3, -32, Material.IRON_BLOCK);
        fill(27, g + 1, -33, 27, g + 2, -33, Material.GRAY_STAINED_GLASS_PANE);
        fill(-26, g + 1, -20, -26, g + 1, -20, Material.BARREL);
        fill(26, g + 1, -60, 26, g + 1, -60, Material.BARREL);
        fill(-12, g + 1, -70, -12, g + 1, -70, Material.BARREL);
        fill(12, g + 1, -14, 12, g + 1, -14, Material.BARREL);

        // ---- Wrecked trains on the centre track ----
        trainCar(t, -56, -46, Material.RED_CONCRETE);
        trainCar(t, -36, -26, Material.ORANGE_CONCRETE);
        fill(-1, t + 4, -32, 1, t + 4, -30, Material.AIR); // torn roof
        fill(-1, t + 2, -34, -1, t + 2, -34, Material.COBWEB);

        // ---- North tunnel wall with three mouths ----
        fill(minX, t, -99, maxX, ceil, -99, Material.DEEPSLATE_BRICKS);
        fill(minX, g, -99, maxX, g + 1, -99, Material.DEEPSLATE_TILES);
        fill(-5, t, -99, 5, y + 4, -99, Material.AIR);    // centre rail tunnel
        fill(-28, g, -99, -18, y + 3, -99, Material.AIR); // west tunnel
        fill(18, g, -99, 28, y + 3, -99, Material.AIR);   // east tunnel
        fill(-6, t, -99, -6, y + 5, -99, Material.DEEPSLATE_TILES);
        fill(6, t, -99, 6, y + 5, -99, Material.DEEPSLATE_TILES);
        fill(-6, y + 5, -99, 6, y + 5, -99, Material.STONE_BRICKS);
        fill(-29, g, -99, -29, y + 4, -99, Material.DEEPSLATE_TILES);
        fill(-17, g, -99, -17, y + 4, -99, Material.DEEPSLATE_TILES);
        fill(-29, y + 4, -99, -17, y + 4, -99, Material.STONE_BRICKS);
        fill(17, g, -99, 17, y + 4, -99, Material.DEEPSLATE_TILES);
        fill(29, g, -99, 29, y + 4, -99, Material.DEEPSLATE_TILES);
        fill(17, y + 4, -99, 29, y + 4, -99, Material.STONE_BRICKS);
        fill(-50, g + 2, -99, -30, g + 3, -99, Material.DEEPSLATE_TILES); // weathering
        fill(30, g + 2, -99, 50, g + 3, -99, Material.DEEPSLATE_TILES);
        fill(-16, g + 4, -99, -10, g + 4, -99, Material.MOSSY_COBBLESTONE);
        fill(10, g + 4, -99, 16, g + 4, -99, Material.MOSSY_COBBLESTONE);
        // Tunnel recesses behind the mouths.
        fill(minX, t, -100, maxX, ceil, -100, Material.DEEPSLATE_TILES);
        fill(-5, t, -100, 5, y + 4, -100, Material.BLACKSTONE);
        fill(-28, g, -100, -18, y + 3, -100, Material.BLACKSTONE);
        fill(18, g, -100, 28, y + 3, -100, Material.BLACKSTONE);
        fill(-27, g + 1, -100, -27, g + 1, -100, Material.COBWEB);
        fill(-18, g, -100, -18, g, -100, Material.BARREL);
        fill(27, g + 1, -100, 27, g + 1, -100, Material.COBWEB);
        fill(18, g, -100, 18, g, -100, Material.BARREL);

        // ---- North approach ----
        fill(-30, g, -98, -7, g, -76, Material.DEEPSLATE_TILES);
        fill(7, g, -98, 30, g, -76, Material.DEEPSLATE_TILES);
        fill(-50, g, -98, -31, g, -76, Material.DEEPSLATE_BRICKS);
        fill(31, g, -98, 50, g, -76, Material.DEEPSLATE_BRICKS);
        for (int z = -94; z <= -80; z += 7) { // approach columns
            fill(-14, g + 1, z, -14, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            fill(14, g + 1, z, 14, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            fill(-13, g + 1, z, -13, g + 1, z, Material.LANTERN);
            fill(13, g + 1, z, 13, g + 1, z, Material.LANTERN);
        }
        // rubble at the mouths
        fill(-24, g + 1, -97, -22, g + 1, -95, Material.COBBLESTONE);
        fill(-23, g + 2, -96, -23, g + 2, -96, Material.COBBLESTONE_SLAB);
        fill(-25, g + 1, -96, -25, g + 1, -96, Material.COBWEB);
        fill(22, g + 1, -97, 24, g + 1, -95, Material.COBBLESTONE);
        fill(23, g + 2, -96, 23, g + 2, -96, Material.COBBLESTONE_SLAB);
        fill(25, g + 1, -96, 25, g + 1, -96, Material.COBWEB);
        fill(-40, g + 1, -90, -38, g + 1, -88, Material.COBBLESTONE);
        fill(38, g + 1, -90, 40, g + 1, -88, Material.MOSSY_COBBLESTONE);

        // ---- Station hall and shop around the core ----
        for (int cx : new int[]{-6, 6}) for (int cz : new int[]{-6, 6}) {
            fill(cx, g + 1, cz, cx, g + 4, cz, Material.OAK_LOG);
        }
        fill(-6, g + 1, -5, -6, g + 3, 5, Material.STONE_BRICKS);
        fill(6, g + 1, -5, 6, g + 3, 5, Material.STONE_BRICKS);
        fill(-6, g + 1, 6, 6, g + 3, 6, Material.STONE_BRICKS);
        fill(-6, g + 1, -6, -3, g + 3, -6, Material.STONE_BRICKS);
        fill(3, g + 1, -6, 6, g + 3, -6, Material.STONE_BRICKS);
        fill(-2, g + 3, -6, 2, g + 3, -6, Material.OAK_PLANKS); // gate lintel
        fill(-1, g + 1, 6, 1, g + 2, 6, Material.AIR);         // south door
        fill(-2, g + 3, 6, 2, g + 3, 6, Material.OAK_PLANKS);
        fill(-6, g + 2, -3, -6, g + 2, -1, Material.AIR);      // window slits
        fill(6, g + 2, 1, 6, g + 2, 3, Material.AIR);
        fill(-6, g + 1, -5, -6, g + 1, -2, Material.MOSSY_STONE_BRICKS); // weathering
        fill(6, g + 1, 2, 6, g + 1, 5, Material.COBBLESTONE);
        fill(-6, g + 1, 4, -6, g + 1, 5, Material.CRACKED_STONE_BRICKS);
        // canopy ring and corner posts, all outside the no-build box
        fill(-8, g + 6, -8, 8, g + 6, -8, Material.SMOOTH_STONE_SLAB);
        fill(-8, g + 6, 8, 8, g + 6, 8, Material.SMOOTH_STONE_SLAB);
        fill(-8, g + 6, -8, -8, g + 6, 8, Material.SMOOTH_STONE_SLAB);
        fill(8, g + 6, -8, 8, g + 6, 8, Material.SMOOTH_STONE_SLAB);
        for (int cx : new int[]{-8, 8}) for (int cz : new int[]{-8, 8}) {
            fill(cx, g + 1, cz, cx, g + 5, cz, Material.OAK_LOG);
            fill(cx, g + 5, cz, cx, g + 5, cz, Material.LANTERN);
        }
        // props just outside the shop walls
        fill(-7, g + 1, -4, -7, g + 1, 4, Material.COBBLESTONE_WALL);
        fill(7, g + 1, -2, 7, g + 1, 3, Material.COBBLESTONE_WALL);
        fill(-4, g + 1, 7, -2, g + 1, 7, Material.OAK_SLAB);
        fill(2, g + 1, 7, 4, g + 1, 7, Material.OAK_SLAB);
        fill(-7, g + 1, -5, -7, g + 1, -5, Material.BARREL);
        fill(7, g + 1, 4, 7, g + 1, 4, Material.BARREL);

        // ---- Ticket barrier and south concourse ----
        fill(-30, g + 1, 12, -3, g + 2, 12, Material.IRON_BARS);
        fill(3, g + 1, 12, 30, g + 2, 12, Material.IRON_BARS);
        for (int x : new int[]{-30, -3, 3, 30}) {
            fill(x, g + 1, 12, x, g + 2, 12, Material.STONE_BRICKS);
        }
        fill(-18, g + 1, 12, -16, g + 2, 12, Material.AIR); // side openings
        fill(16, g + 1, 12, 18, g + 2, 12, Material.AIR);
        fill(-19, g + 1, 12, -19, g + 2, 12, Material.STONE_BRICKS);
        fill(-15, g + 1, 12, -15, g + 2, 12, Material.STONE_BRICKS);
        fill(15, g + 1, 12, 15, g + 2, 12, Material.STONE_BRICKS);
        fill(19, g + 1, 12, 19, g + 2, 12, Material.STONE_BRICKS);
        for (int x = -24; x <= 24; x += 12) { // planters
            fill(x, g + 1, 20, x, g + 1, 22, Material.STONE_BRICKS);
            fill(x, g + 2, 20, x, g + 2, 22, Material.OAK_LEAVES);
        }
        for (int x = -18; x <= 18; x += 12) {
            fill(x, g + 3, 12, x, g + 3, 12, Material.LANTERN);
        }
        // south wall with the exit arch
        fill(minX, t, 29, maxX, ceil, 29, Material.STONE_BRICKS);
        fill(-6, g, 29, -6, y + 4, 29, Material.DEEPSLATE_TILES);
        fill(6, g, 29, 6, y + 4, 29, Material.DEEPSLATE_TILES);
        fill(-5, y, 29, 5, y + 4, 29, Material.AIR);
        fill(-5, y + 4, 29, 5, y + 4, 29, Material.DEEPSLATE_TILES);
        fill(-5, g, 30, 5, y + 4, 30, Material.BLACKSTONE);
        fill(-20, g + 2, 29, -8, g + 2, 29, Material.DEEPSLATE_TILES);
        fill(8, g + 2, 29, 20, g + 2, 29, Material.DEEPSLATE_TILES);

        // ---- Flank maintenance rooms ----
        fill(-45, g + 1, -30, -32, g + 3, -30, Material.COBBLESTONE);
        fill(-45, g + 1, -15, -32, g + 3, -15, Material.COBBLESTONE);
        fill(-45, g + 1, -30, -45, g + 3, -15, Material.COBBLESTONE);
        fill(-32, g + 1, -30, -32, g + 3, -26, Material.COBBLESTONE);
        fill(-32, g + 1, -20, -32, g + 3, -15, Material.COBBLESTONE);
        fill(-45, g + 4, -30, -32, g + 4, -15, Material.STONE_BRICKS);
        fill(-32, g + 3, -25, -32, g + 3, -21, Material.STONE_BRICK_SLAB);
        fill(-44, g + 1, -29, -44, g + 2, -27, Material.BARREL);
        fill(-43, g + 1, -16, -43, g + 1, -16, Material.CAULDRON);
        fill(-44, g + 3, -29, -44, g + 3, -29, Material.COBWEB);
        fill(-38, g + 3, -22, -38, g + 3, -22, Material.SEA_LANTERN);
        fill(-36, g + 1, -28, -34, g + 1, -26, Material.COBBLESTONE_SLAB);
        fill(32, g + 1, -30, 45, g + 3, -30, Material.COBBLESTONE);
        fill(32, g + 1, -15, 45, g + 3, -15, Material.COBBLESTONE);
        fill(45, g + 1, -30, 45, g + 3, -15, Material.COBBLESTONE);
        fill(32, g + 1, -30, 32, g + 3, -26, Material.COBBLESTONE);
        fill(32, g + 1, -20, 32, g + 3, -15, Material.COBBLESTONE);
        fill(32, g + 4, -30, 45, g + 4, -15, Material.STONE_BRICKS);
        fill(32, g + 3, -25, 32, g + 3, -21, Material.STONE_BRICK_SLAB);
        fill(44, g + 1, -29, 44, g + 2, -27, Material.BARREL);
        fill(43, g + 1, -16, 43, g + 1, -16, Material.CAULDRON);
        fill(44, g + 3, -29, 44, g + 3, -29, Material.COBWEB);
        fill(38, g + 3, -22, 38, g + 3, -22, Material.SEA_LANTERN);
        fill(34, g + 1, -28, 36, g + 1, -26, Material.COBBLESTONE_SLAB);

        // ---- Right-hand catwalk ----
        for (int i = 0; i < 5; i++) { // stairs up
            fill(30, g + 1 + i, -20 + i, 31, g + 1 + i, -20 + i, Material.STONE_BRICKS);
        }
        fill(30, g + 5, -15, 31, g + 5, 7, Material.OAK_SLAB);
        for (int z = -15; z <= 7; z += 11) { // deck posts
            fill(30, g + 1, z, 30, g + 4, z, Material.OAK_LOG);
            fill(31, g + 1, z, 31, g + 4, z, Material.OAK_LOG);
        }
        fill(31, g + 6, -15, 31, g + 6, 7, Material.OAK_FENCE);
        fill(30, g + 6, -14, 30, g + 6, 5, Material.OAK_FENCE);
        for (int i = 0; i < 5; i++) { // stairs back down near the hall
            fill(30, g + 4 - i, 8 + i, 31, g + 4 - i, 8 + i, Material.STONE_BRICKS);
        }
        fill(31, g + 7, -10, 31, g + 7, -10, Material.LANTERN);
        fill(31, g + 7, 0, 31, g + 7, 0, Material.LANTERN);

        // ---- Left overlook balcony ----
        fill(-34, g + 5, 0, -31, g + 5, 4, Material.OAK_SLAB);
        fill(-34, g + 6, 4, -31, g + 6, 4, Material.OAK_FENCE);
        fill(-34, g + 6, 0, -34, g + 6, 4, Material.OAK_FENCE);
        fill(-34, g + 1, 0, -34, g + 4, 0, Material.OAK_LOG);
        fill(-34, g + 1, 4, -34, g + 4, 4, Material.OAK_LOG);
        for (int i = 0; i < 5; i++) {
            fill(-31, g + 1 + i, -1 + i, -31, g + 1 + i, -1 + i, Material.STONE_BRICKS);
        }

        // ---- Atmosphere ----
        for (int z = -95; z <= -15; z += 16) { // trench-edge lanterns
            fill(-7, g + 1, z, -7, g + 1, z, Material.LANTERN);
            fill(7, g + 1, z, 7, g + 1, z, Material.LANTERN);
        }
        fill(-6, g + 4, -98, -6, g + 4, -98, Material.COBWEB);
        fill(6, g + 4, -98, 6, g + 4, -98, Material.COBWEB);
        fill(-30, g + 1, -70, -29, g + 1, -68, Material.MOSSY_COBBLESTONE);
        fill(29, g + 1, -50, 30, g + 1, -48, Material.MOSSY_COBBLESTONE);
        fill(-12, g, -80, -11, g, -78, Material.CRACKED_STONE_BRICKS);
        fill(11, g, -30, 12, g, -28, Material.CRACKED_STONE_BRICKS);
        fill(-6, t + 3, -90, -6, t + 3, -90, Material.COBWEB);
        fill(6, t + 3, -70, 6, t + 3, -70, Material.COBWEB);
    }

    /** One wrecked subway car sitting on the centre track. */
    private void trainCar(int t, int z1, int z2, Material accent) {
        fill(-2, t + 1, z1, 2, t + 3, z2, Material.GRAY_CONCRETE);
        fill(-1, t + 1, z1 + 1, 1, t + 3, z2 - 1, Material.AIR);
        fill(-2, t + 1, z1 + 1, -2, t + 1, z2 - 1, accent); // skirt stripe
        fill(2, t + 1, z1 + 1, 2, t + 1, z2 - 1, accent);
        fill(-2, t + 2, z1 + 1, -2, t + 2, z2 - 1, Material.GRAY_STAINED_GLASS_PANE); // windows
        fill(2, t + 2, z1 + 1, 2, t + 2, z2 - 1, Material.GRAY_STAINED_GLASS_PANE);
        fill(-1, t + 1, z2, 1, t + 2, z2, Material.AIR); // end door
        fill(-2, t + 4, z1, 2, t + 4, z2, Material.GRAY_CONCRETE); // roof
        fill(-1, t + 5, z1 + 1, 1, t + 5, z2 - 1, Material.OAK_SLAB);
        fill(0, t + 1, z1 - 1, 0, t + 1, z1 - 1, Material.OAK_FENCE); // coupler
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
