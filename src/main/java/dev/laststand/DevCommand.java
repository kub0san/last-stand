package dev.laststand;

import dev.laststand.arena.Arena;
import dev.laststand.arena.ArenaWorld;
import dev.laststand.core.BlockPos;
import dev.laststand.core.CommandArgs;
import dev.laststand.core.BuildRules.Verdict;
import dev.laststand.core.HelpTopic;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.game.Game;
import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Development tools; everything works from the console. */
final class DevCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN = "laststand.admin";
    private static final List<String> BLOCK_NAMES = Arrays.stream(Material.values())
            .filter(Material::isBlock)
            .map(m -> m.name().toLowerCase(Locale.ROOT))
            .toList();

    private final Arena arena;
    private final ZombieSpawner zombies;
    private final Game game;
    private final boolean mapPresets;
    private final Map<String, Subcommand> subs = new LinkedHashMap<>();

    DevCommand(Arena arena, ZombieSpawner zombies, Game game, boolean mapPresets) {
        this.mapPresets = mapPresets;
        this.game = game;
        this.arena = arena;
        this.zombies = zombies;
        registerSubcommands();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null) {
            // Unknown subcommand: keep the old behavior (non-admins heard "No permission", admins got the usage line).
            if (!sender.hasPermission(ADMIN)) {
                sender.sendMessage("No permission");
                return true;
            }
            return false;
        }
        if (sub.permission() != null && !sender.hasPermission(sub.permission())) {
            sender.sendMessage("No permission");
            return true;
        }
        if (sub.lobbyOnly() && game.match().phase() != Match.Phase.LOBBY) {
            sender.sendMessage("Stop the match first");
            return true;
        }
        if (sub.mapPresets() && !mapPresets) {
            sender.sendMessage("Map presets overwrite the world and are off. Set map-presets: true to allow them.");
            return true;
        }
        try {
            sub.handler().run(sender, args);
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            sender.sendMessage("usage: " + sub.usage());
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return CommandArgs.matching(visibleNames(sender), args[0]);
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null || (sub.permission() != null && !sender.hasPermission(sub.permission()))) return List.of();
        return sub.completer().complete(sender, args);
    }

    /** Subcommand names the sender may use, in registry order. */
    private List<String> visibleNames(CommandSender sender) {
        return subs.values().stream()
                .filter(s -> s.permission() == null || sender.hasPermission(s.permission()))
                .filter(s -> mapPresets || !s.mapPresets())
                .map(Subcommand::name)
                .toList();
    }

    /** z anchors worth trying for /laststand wall: spawn, core and the arena edges. */
    private List<String> arenaZValues() {
        var bounds = arena.rules().arena();
        return List.of(
                String.valueOf(arena.spawns().get(0).z()),
                String.valueOf(arena.core().getBlockZ()),
                String.valueOf(bounds.min().z()),
                String.valueOf(bounds.max().z()));
    }

    private void register(Subcommand sub) {
        subs.put(sub.name(), sub);
    }

    private void registerSubcommands() {
        register(new Subcommand("join", null, "/laststand join", "Join the match", false, false,
                (sender, args) -> {
                    if (!(sender instanceof Player player)) sender.sendMessage("Players only");
                    else sender.sendMessage(game.join(player) ? "Done: join" : "Nothing to do");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("leave", null, "/laststand leave", "Leave the match", false, false,
                (sender, args) -> {
                    if (!(sender instanceof Player player)) sender.sendMessage("Players only");
                    else sender.sendMessage(game.leave(player) ? "Done: leave" : "Nothing to do");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("ready", null, "/laststand ready", "Toggle ready to skip the rest of the day",
                false, false,
                (sender, args) -> {
                    if (!(sender instanceof Player player)) sender.sendMessage("Players only");
                    else sender.sendMessage(game.ready(player));
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("advancements", null, "/laststand advancements",
                "Open your advancement progress", false, false,
                (sender, args) -> {
                    if (sender instanceof Player player) game.openAdvancements(player);
                    else sender.sendMessage("Players only");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("start", ADMIN, "/laststand start [dry]",
                "Start a match; dry runs without players", false, false,
                (sender, args) -> sender.sendMessage(game.start(args.length > 1 && args[1].equalsIgnoreCase("dry"))),
                (sender, args) -> args.length == 2 ? CommandArgs.matching(List.of("dry"), args[1]) : List.of()));
        register(new Subcommand("stop", ADMIN, "/laststand stop", "Stop the current match", false, false,
                (sender, args) -> game.stop(), Subcommand.NO_COMPLETION));
        register(new Subcommand("skip", ADMIN, "/laststand skip", "Skip the current day", false, false,
                (sender, args) -> game.match().skipDay(), Subcommand.NO_COMPLETION));
        register(new Subcommand("testmap", ADMIN, "/laststand testmap", "Build the flat test arena",
                true, true,
                (sender, args) -> {
                    testMap();
                    sender.sendMessage("Test map built");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("firstmap", ADMIN, "/laststand firstmap", "Build the first map preset",
                true, true,
                (sender, args) -> {
                    firstMap();
                    sender.sendMessage("First map built");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("subwaymap", ADMIN, "/laststand subwaymap", "Build the subway map preset",
                true, true,
                (sender, args) -> {
                    subwayMap();
                    sender.sendMessage("Subway map built");
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("setup", ADMIN, "/laststand setup [testmap|firstmap|subwaymap]",
                "Lock the world down and build a map preset", true, true,
                (sender, args) -> {
                    String preset = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "subwaymap";
                    ArenaWorld.lockDown(arena.world());
                    switch (preset) {
                        case "testmap" -> testMap();
                        case "firstmap" -> firstMap();
                        case "subwaymap" -> subwayMap();
                        default -> throw new IllegalArgumentException();
                    }
                    sender.sendMessage("Arena set up: " + preset);
                },
                (sender, args) -> args.length == 2
                        ? CommandArgs.matching(List.of("testmap", "firstmap", "subwaymap"), args[1])
                        : List.of()));
        register(new Subcommand("wall", ADMIN, "/laststand wall <z> <height> [material]",
                "Place a wall across the arena at z", false, false,
                (sender, args) -> {
                    int z = CommandArgs.intAt(args, 1);
                    int height = CommandArgs.intAt(args, 2);
                    Material m = args.length > 3 ? Material.valueOf(args[3].toUpperCase(Locale.ROOT))
                            : Material.OAK_PLANKS;
                    sender.sendMessage("Placed " + wall(z, height, m) + " blocks");
                },
                (sender, args) -> switch (args.length) {
                    case 2 -> CommandArgs.matching(arenaZValues(), args[1]);
                    case 3 -> CommandArgs.matching(CommandArgs.ints(1, 8), args[2]);
                    case 4 -> CommandArgs.matching(BLOCK_NAMES, args[3]);
                    default -> List.of();
                }));
        register(new Subcommand("spawn", ADMIN, "/laststand spawn <type> [count]", "Spawn zombies",
                false, false,
                (sender, args) -> {
                    ZombieType type = CommandArgs.enumAt(ZombieType.class, args, 1);
                    int count = args.length > 2 ? Math.clamp(CommandArgs.intAt(args, 2), 1, 50) : 1;
                    for (int i = 0; i < count; i++) zombies.spawn(type, 1);
                    sender.sendMessage("Spawned " + count + " " + type);
                },
                (sender, args) -> switch (args.length) {
                    case 2 -> CommandArgs.matching(CommandArgs.names(ZombieType.values()), args[1]);
                    case 3 -> CommandArgs.matching(List.of("1", "5", "10", "25", "50"), args[2]);
                    default -> List.of();
                }));
        register(new Subcommand("modifier", ADMIN, "/laststand modifier <none|fog|swarm|climbers>",
                "Force tonight's night modifier", false, false,
                (sender, args) -> sender.sendMessage(game.forceModifier(CommandArgs.enumAt(Modifier.class, args, 1))),
                (sender, args) -> args.length == 2
                        ? CommandArgs.matching(CommandArgs.names(Modifier.values()), args[1]) : List.of()));
        register(new Subcommand("status", ADMIN, "/laststand status", "Show match and world state",
                false, false,
                (sender, args) -> {
                    var m = game.match();
                    sender.sendMessage("phase=" + m.phase() + " night=" + m.night() + " shop=" + m.shop());
                    sender.sendMessage("placed=" + arena.placed().size() + " zombies=" + zombies.alive().size());
                    zombies.alive().forEach(z -> sender.sendMessage(String.format(Locale.ROOT, "%s %.1f %.1f %.1f",
                            z.getName(), z.getX(), z.getY(), z.getZ())));
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("clear", ADMIN, "/laststand clear", "Remove all live zombies", false, false,
                (sender, args) -> zombies.clear(), Subcommand.NO_COMPLETION));
        register(new Subcommand("reset", ADMIN, "/laststand reset", "Remove zombies and placed blocks",
                true, false,
                (sender, args) -> {
                    zombies.clear();
                    arena.removePlaced();
                },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("help", null, "/laststand help [topic]", "List what you can do",
                false, false,
                this::help,
                (sender, args) -> args.length == 2
                        ? CommandArgs.matching(helpNames(sender), args[1]) : List.of()));
    }

    /** Guide topics plus the subcommands the sender can use, for help completion. */
    private List<String> helpNames(CommandSender sender) {
        boolean admin = sender.hasPermission(ADMIN);
        List<String> names = new ArrayList<>(HelpTopic.visible(admin).stream().map(HelpTopic::id).toList());
        names.addAll(visibleNames(sender));
        return names;
    }

    /** Lists the guide topics (and, for admins, the subcommands), or prints one topic. */
    private void help(CommandSender sender, String[] args) {
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length < 2) {
            HelpTopic.visible(admin).forEach(t -> sender.sendMessage(t.id() + " - " + t.title()));
            sender.sendMessage("Use /laststand help <topic>");
            if (admin) {
                visibleNames(sender).forEach(name -> {
                    Subcommand sub = subs.get(name);
                    sender.sendMessage(sub.usage() + " - " + sub.summary());
                });
            }
            return;
        }
        HelpTopic topic = HelpTopic.byName(args[1]);
        if (topic != null && (admin || !topic.admin())) {
            topic.lines().forEach(sender::sendMessage);
            return;
        }
        Subcommand sub = subs.get(args[1].toLowerCase(Locale.ROOT));
        if (sub != null && visibleNames(sender).contains(sub.name())) {
            sender.sendMessage(sub.usage() + " - " + sub.summary());
            return;
        }
        sender.sendMessage("No help for " + args[1]);
    }

    /** A wall across the whole arena, tracked as if players had built it. */
    private int wall(int z, int height, Material material) {
        var bounds = arena.rules().arena();
        int base = arena.core().getBlockY(); // walk level, not arena min.y (the trench bed)
        int count = 0;
        for (int x = bounds.min().x(); x <= bounds.max().x(); x++) {
            for (int y = base; y < base + height; y++) {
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
        int floor = arena.core().getBlockY() - 1; // walk level is the core y (100), not arena min.y (95, the trench bed)
        for (int x = b.min().x() - 1; x <= b.max().x() + 1; x++) {
            for (int z = b.min().z() - 1; z <= b.max().z() + 1; z++) {
                boolean edge = x < b.min().x() || x > b.max().x() || z < b.min().z() || z > b.max().z();
                arena.world().getBlockAt(x, floor, z).setType(edge ? Material.BARRIER : Material.SMOOTH_STONE);
                for (int y = floor + 1; y <= b.max().y(); y++) {
                    arena.world().getBlockAt(x, y, z).setType(edge ? Material.BARRIER : Material.AIR);
                }
            }
        }
        // subwayMap decorates past the arena edge (north tunnels, south passage); reset that band too.
        for (int z = b.min().z() - 4; z <= b.max().z() + 4; z++) {
            if (z >= b.min().z() - 1 && z <= b.max().z() + 1) continue; // the main loop already covers this
            for (int x = b.min().x(); x <= b.max().x(); x++) {
                for (int yy = b.min().y(); yy <= b.max().y(); yy++) {
                    arena.world().getBlockAt(x, yy, z).setType(
                            yy < floor ? Material.STONE : yy == floor ? Material.SMOOTH_STONE : Material.AIR);
                }
            }
        }
        arena.core().getBlock().setType(Material.EMERALD_BLOCK);
    }

    /** A first arena on the testmap base: dressed floors, shop hall, spawn-to-core lane, cover and a back platform. */
    private void firstMap() {
        testMap();
        var b = arena.rules().arena();
        int y = arena.core().getBlockY(); // walk level (100), not arena min.y (95 trench bed)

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
        fill(-3, y, 9, 3, y, 9, Material.OAK_SLAB);
    }

    /**
     * Long, abandoned underground subway station: a wide central track trench, two upper side
     * lanes, three tunnel mouths in the north wall, a shop hold around the core and a concourse
     * to the south. Rusty copper, cracked masonry and very sparse lighting.
     */
    private void subwayMap() {
        testMap();
        var b = arena.rules().arena();
        int y = arena.core().getBlockY();              // walk level (100)
        int g = y - 1;                                // platform surface block (99)
        int t = y - 5;                                // track trench bed (95)
        int ceil = y + 12;                            // station ceiling (112)
        int minX = b.min().x(), maxX = b.max().x(), minZ = b.min().z(), maxZ = b.max().z();
        int spawnZ = arena.spawns().get(0).z();

        // ---- Shell: packed mass below the walk level, roof and side walls ----
        fill(minX, b.min().y(), minZ, maxX, g, maxZ, Material.STONE_BRICKS);
        fill(minX, ceil, minZ, maxX, ceil + 1, maxZ, Material.DEEPSLATE_TILES);
        fill(minX, y, minZ, minX, ceil - 1, maxZ, Material.DEEPSLATE_BRICKS);
        fill(maxX, y, minZ, maxX, ceil - 1, maxZ, Material.DEEPSLATE_BRICKS);
        // rust bands and grime along both side walls
        fill(minX + 1, y + 2, minZ, minX + 1, y + 2, maxZ, Material.OXIDIZED_COPPER);
        fill(maxX - 1, y + 2, minZ, maxX - 1, y + 2, maxZ, Material.OXIDIZED_COPPER);
        fill(minX + 1, y + 7, minZ, minX + 1, y + 7, maxZ, Material.POLISHED_BLACKSTONE);
        fill(maxX - 1, y + 7, minZ, maxX - 1, y + 7, maxZ, Material.POLISHED_BLACKSTONE);
        for (int z = minZ; z <= maxZ; z += 9) { // copper grime patches
            fill(minX + 1, y + 3, z, minX + 1, y + 4, z + 2, Material.WEATHERED_COPPER);
            fill(maxX - 1, y + 5, z + 4, maxX - 1, y + 6, z + 5, Material.EXPOSED_COPPER);
        }

        // ---- Vaulted roof ribs, girders and a few dead fluorescent tubes ----
        for (int z = minZ + 8; z <= maxZ - 2; z += 12) {
            if (Math.abs(z - spawnZ) <= 5) continue;
            fill(minX, ceil - 1, z, maxX, ceil - 1, z, Material.DEEPSLATE_TILES);
            fill(-28, ceil - 2, z, 28, ceil - 2, z, Material.POLISHED_BLACKSTONE_BRICKS);
            fill(-20, ceil - 3, z, -12, ceil - 3, z, Material.BLACKSTONE);
            fill(12, ceil - 3, z, 20, ceil - 3, z, Material.BLACKSTONE);
            fill(-28, ceil - 2, z, -28, ceil - 2, z, Material.DEEPSLATE_TILE_SLAB);
            fill(28, ceil - 2, z, 28, ceil - 2, z, Material.DEEPSLATE_TILE_SLAB);
        }
        for (int z = minZ + 14; z <= maxZ - 8; z += 24) {
            int x = (Math.floorDiv(z, 24) & 1) == 0 ? -12 : 12;
            fill(x, ceil - 2, z, x, ceil - 2, z, Material.IRON_CHAIN);
            fill(x, ceil - 3, z, x, ceil - 5, z, Material.END_ROD);
        }
        // broken open patches in the roof
        for (int z : new int[]{-124, -76, -48, -8}) {
            fill(-14, ceil, z, -6, ceil, z + 3, Material.AIR);
            fill(-10, ceil - 1, z, -10, ceil - 1, z + 1, Material.IRON_CHAIN);
            fill(-8, ceil - 1, z + 2, -8, ceil - 1, z + 2, Material.IRON_CHAIN);
        }
        // frame the hole above the spawn no-build box
        fill(-5, ceil, spawnZ - 5, -5, ceil, spawnZ + 5, Material.OXIDIZED_COPPER);
        fill(5, ceil, spawnZ - 5, 5, ceil, spawnZ + 5, Material.OXIDIZED_COPPER);
        fill(-5, ceil, spawnZ - 5, 5, ceil, spawnZ - 5, Material.OXIDIZED_COPPER);
        fill(-5, ceil, spawnZ + 5, 5, ceil, spawnZ + 5, Material.OXIDIZED_COPPER);

        // ---- Central track trench running the full length ----
        fill(-6, t + 1, minZ, 6, g, -14, Material.AIR);
        fill(-6, t, minZ, 6, t, -14, Material.GRAVEL);
        fill(-6, t, minZ, -5, t, -14, Material.ANDESITE);
        fill(5, t, minZ, 6, t, -14, Material.ANDESITE);
        for (int z = minZ + 4; z <= -16; z += 3) fill(-2, t + 1, z, 2, t + 1, z, Material.DARK_OAK_SLAB); // sleepers
        fill(-3, t + 1, minZ + 4, -3, t + 1, -16, Material.IRON_BLOCK); // rails one above the bed
        fill(3, t + 1, minZ + 4, 3, t + 1, -16, Material.IRON_BLOCK);
        fill(-7, t, minZ, -7, g - 1, -14, Material.DEEPSLATE_BRICKS);
        fill(7, t, minZ, 7, g - 1, -14, Material.DEEPSLATE_BRICKS);
        fill(-7, g, minZ, -7, g, -14, Material.YELLOW_CONCRETE);
        fill(7, g, minZ, 7, g, -14, Material.YELLOW_CONCRETE);
        for (int i = 0; i <= 4; i++) { // ramp up at the south end
            fill(-6, t, -18 + i, 6, t + i, -18 + i, Material.STONE_BRICKS);
        }
        // buffer stop at the trench south end, centre left open so walkers can take the ramp up
        fill(-6, t + 1, -19, -4, t + 3, -19, Material.POLISHED_BLACKSTONE);
        fill(4, t + 1, -19, 6, t + 3, -19, Material.POLISHED_BLACKSTONE);
        // rubble and puddles resting on the bed, clear of both rails
        fill(-4, t, -110, -2, t, -108, Material.COBBLESTONE);
        fill(2, t, -66, 4, t, -64, Material.MOSSY_COBBLESTONE);
        fill(-5, t, -34, -3, t, -33, Material.GRAVEL);
        fill(-2, t, -96, 2, t, -92, Material.GRAY_STAINED_GLASS);
        fill(-2, t, -52, 1, t, -50, Material.GRAY_STAINED_GLASS);
        // bed-edge markers so the trench reads from the platform, kept off the rails
        for (int z : new int[]{-100, -60, -20}) {
            fill(-5, t + 1, z, -5, t + 1, z, Material.SEA_LANTERN);
            fill(5, t + 1, z, 5, t + 1, z, Material.SEA_LANTERN);
        }
        // solid spawn platform so zombies stand at walk level, not on the trench bed
        fill(-4, t, spawnZ - 4, 4, g, spawnZ + 4, Material.STONE_BRICKS);
        fill(-4, g, spawnZ - 4, 4, g, spawnZ + 4, Material.DEEPSLATE_TILES);
        for (int x = -4; x <= 4; x++) { // hazard edge
            Material edge = Math.floorMod(x, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
            fill(x, g, spawnZ - 4, x, g, spawnZ - 4, edge);
            fill(x, g, spawnZ + 4, x, g, spawnZ + 4, edge);
        }
        for (int z = spawnZ - 4; z <= spawnZ + 4; z++) {
            Material edge = Math.floorMod(z, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
            fill(-4, g, z, -4, g, z, edge);
            fill(4, g, z, 4, g, z, edge);
        }

        // ---- Upper side lanes ----
        fill(-48, g, minZ + 2, -8, g, -10, Material.POLISHED_ANDESITE);
        fill(8, g, minZ + 2, 48, g, -10, Material.POLISHED_ANDESITE);
        fill(-48, g, minZ + 2, -46, g, -10, Material.SMOOTH_STONE);
        fill(46, g, minZ + 2, 48, g, -10, Material.SMOOTH_STONE);
        fill(-10, g, minZ + 2, -9, g, -10, Material.SMOOTH_STONE);
        fill(9, g, minZ + 2, 10, g, -10, Material.SMOOTH_STONE);
        fill(-8, g, minZ + 2, -8, g, -10, Material.YELLOW_CONCRETE);
        fill(8, g, minZ + 2, 8, g, -10, Material.YELLOW_CONCRETE);
        // edge barrier segments with gaps
        fill(-7, y, minZ + 4, -7, y, -16, Material.COBBLESTONE_WALL);
        fill(7, y, minZ + 4, 7, y, -16, Material.COBBLESTONE_WALL);
        for (int z : new int[]{-120, -90, -60, -30}) { // crossing bridges
            fill(-8, g, z, 8, g, z + 2, Material.STONE_BRICKS);
            fill(-8, y, z, 8, y, z, Material.IRON_BARS);
            fill(-8, y, z + 2, 8, y, z + 2, Material.IRON_BARS);
            fill(-7, y, z, -7, y, z + 2, Material.AIR);
            fill(7, y, z, 7, y, z + 2, Material.AIR);
            fill(-8, y, z + 1, -8, y, z + 1, Material.AIR);
            fill(8, y, z + 1, 8, y, z + 1, Material.AIR);
        }

        // ---- North wall: one main track tunnel and two flanking side tunnels ----
        fill(minX, y, minZ, maxX, ceil - 1, minZ, Material.DEEPSLATE_BRICKS);
        fill(minX, y, minZ + 1, maxX, ceil - 1, minZ + 1, Material.DEEPSLATE_TILES);
        // weathering, kept outside the mouth rectangles
        fill(minX, y + 4, minZ + 1, -36, y + 4, minZ + 1, Material.MOSSY_STONE_BRICKS);
        fill(36, y + 4, minZ + 1, maxX, y + 4, minZ + 1, Material.MOSSY_STONE_BRICKS);
        fill(-50, y + 2, minZ + 1, -36, y + 3, minZ + 1, Material.CRACKED_DEEPSLATE_BRICKS);
        fill(36, y + 2, minZ + 1, 50, y + 3, minZ + 1, Material.CRACKED_DEEPSLATE_BRICKS);
        // carve the three mouths through the full wall depth
        fill(-7, t + 1, minZ, 7, ceil - 3, minZ + 1, Material.AIR); // centre mouth x-7..7 y96..109
        fill(-34, y, minZ, -18, y + 8, minZ + 1, Material.AIR);     // west mouth
        fill(18, y, minZ, 34, y + 8, minZ + 1, Material.AIR);       // east mouth
        // deep tunnels beyond the mouths: floor, ceiling and side lining out to a back wall
        int mouthBack = minZ - 4;
        fill(-7, t, minZ - 1, 7, t, mouthBack, Material.GRAVEL);
        fill(-7, ceil - 2, minZ - 1, 7, ceil - 2, mouthBack, Material.DEEPSLATE_TILES);
        fill(-8, t + 1, minZ - 1, -8, ceil - 3, mouthBack, Material.DEEPSLATE_BRICKS);
        fill(8, t + 1, minZ - 1, 8, ceil - 3, mouthBack, Material.DEEPSLATE_BRICKS);
        for (int s : new int[]{-1, 1}) {
            fill(s * 18, g, minZ - 1, s * 34, g, mouthBack, Material.DEEPSLATE_TILES);
            fill(s * 18, ceil - 2, minZ - 1, s * 34, ceil - 2, mouthBack, Material.DEEPSLATE_TILES);
            fill(s * 17, y, minZ - 1, s * 17, y + 8, mouthBack, Material.DEEPSLATE_BRICKS);
            fill(s * 35, y, minZ - 1, s * 35, y + 8, mouthBack, Material.DEEPSLATE_BRICKS);
        }
        // dark back walls closing each tunnel, with red signal accents
        fill(-7, t + 1, mouthBack, 7, ceil - 3, mouthBack, Material.DEEPSLATE_TILES);
        fill(-34, y, mouthBack, -18, y + 8, mouthBack, Material.DEEPSLATE_TILES);
        fill(18, y, mouthBack, 34, y + 8, mouthBack, Material.DEEPSLATE_TILES);
        fill(-2, y + 5, mouthBack, 2, y + 5, mouthBack, Material.REDSTONE_BLOCK); // dead signal
        fill(-1, y + 6, mouthBack, 1, y + 6, mouthBack, Material.RED_STAINED_GLASS);
        fill(-26, y + 5, mouthBack, -25, y + 5, mouthBack, Material.REDSTONE_BLOCK);
        fill(-25, y + 6, mouthBack, -25, y + 6, mouthBack, Material.RED_STAINED_GLASS);
        fill(25, y + 5, mouthBack, 26, y + 5, mouthBack, Material.REDSTONE_BLOCK);
        fill(25, y + 6, mouthBack, 25, y + 6, mouthBack, Material.RED_STAINED_GLASS);
        // jambs and arches framing each opening on both wall faces
        fill(-8, t, minZ, -8, ceil - 2, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(8, t, minZ, 8, ceil - 2, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-8, ceil - 2, minZ, 8, ceil - 2, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-35, y, minZ, -35, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-17, y, minZ, -17, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-35, y + 9, minZ, -17, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(17, y, minZ, 17, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(35, y, minZ, 35, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(17, y + 9, minZ, 35, y + 9, minZ + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        // dim lights at the north end, clear of the mouths and the spawn box
        fill(0, 108, -152, 0, 111, -152, Material.IRON_CHAIN);
        fill(0, 107, -152, 0, 107, -152, Material.SOUL_LANTERN);
        for (int x : new int[]{-10, 10, -16, 16, -36, 36}) {
            fill(x, y + 3, minZ + 1, x, y + 3, minZ + 1, Material.LANTERN);
        }

        // ---- Spawn chamber frames (clear of the spawn no-build box) ----
        for (int z : new int[]{spawnZ - 5, spawnZ + 5}) {
            fill(-6, y, z, -6, y + 8, z, Material.OXIDIZED_COPPER);
            fill(6, y, z, 6, y + 8, z, Material.OXIDIZED_COPPER);
            fill(-6, y + 8, z, 6, y + 8, z, Material.WEATHERED_COPPER);
            fill(-5, y + 9, z, 5, y + 9, z, Material.OXIDIZED_COPPER);
            fill(-2, y + 9, z, 2, y + 9, z, Material.RED_STAINED_GLASS);
        }
        for (int z : new int[]{spawnZ - 12, spawnZ + 12}) {
            fill(-14, y, z, -14, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            fill(14, y, z, 14, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            fill(-13, y + 1, z, -13, y + 1, z, Material.SOUL_LANTERN);
            fill(13, y + 1, z, 13, y + 1, z, Material.SOUL_LANTERN);
        }
        fill(-8, g, spawnZ - 4, -8, g, spawnZ + 4, Material.YELLOW_CONCRETE);
        fill(8, g, spawnZ - 4, 8, g, spawnZ + 4, Material.YELLOW_CONCRETE);
        fill(-8, g, spawnZ - 1, -8, g, spawnZ + 1, Material.BLACK_CONCRETE);
        fill(8, g, spawnZ - 1, 8, g, spawnZ + 1, Material.BLACK_CONCRETE);

        // ---- Repeated hall bays: pillars, ribs and braces ----
        for (int z = minZ + 20; z <= -20; z += 12) {
            if (Math.abs(z - spawnZ) <= 5) continue;
            fill(-12, y, z, -12, ceil - 1, z, Material.DEEPSLATE_TILES);
            fill(12, y, z, 12, ceil - 1, z, Material.DEEPSLATE_TILES);
            fill(-20, y, z, -20, ceil - 1, z, Material.STONE_BRICKS);
            fill(20, y, z, 20, ceil - 1, z, Material.STONE_BRICKS);
            fill(-28, y, z, -28, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            fill(28, y, z, 28, ceil - 1, z, Material.DEEPSLATE_BRICKS);
            // jagged broken crowns instead of clean rectangular cuts
            fill(-12, ceil - 1, z, -12, ceil - 1, z, Material.CRACKED_DEEPSLATE_BRICKS);
            fill(20, ceil - 1, z, 20, ceil - 1, z, Material.COBBLESTONE_SLAB);
            fill(-28, ceil - 5, z, 28, ceil - 5, z, Material.POLISHED_BLACKSTONE_BRICKS);
            // chains hang from the roof rather than floating in mid air
            fill(-24, ceil - 4, z, -24, ceil - 1, z, Material.IRON_CHAIN);
            fill(24, ceil - 4, z, 24, ceil - 1, z, Material.IRON_CHAIN);
            if (Math.floorMod(z, 36) == 0) {
                fill(-20, y + 5, z, -18, y + 5, z, Material.POLISHED_BLACKSTONE_BRICKS);
                fill(18, y + 5, z, 20, y + 5, z, Material.POLISHED_BLACKSTONE_BRICKS);
                fill(-18, y + 4, z, -18, y + 4, z, Material.SOUL_LANTERN);
                fill(18, y + 4, z, 18, y + 4, z, Material.SOUL_LANTERN);
            }
        }

        // ---- Bulkhead arch into the station hall ----
        fill(-24, y, -12, 24, ceil - 1, -12, Material.DEEPSLATE_BRICKS);
        fill(-9, y, -12, 9, y + 8, -12, Material.AIR);
        fill(-24, y, -12, -15, y + 5, -12, Material.AIR);
        fill(15, y, -12, 24, y + 5, -12, Material.AIR);
        fill(-9, y + 8, -12, 9, y + 8, -12, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-12, y, -12, -12, ceil - 1, -12, Material.STONE_BRICKS);
        fill(12, y, -12, 12, ceil - 1, -12, Material.STONE_BRICKS);

        // ---- Shop hold: platform ring around the no-build core ----
        fill(-12, g, -10, 12, g, 12, Material.POLISHED_ANDESITE);
        fill(-12, g, -10, 12, g, -7, Material.SMOOTH_STONE);
        fill(-12, g, 9, 12, g, 12, Material.SMOOTH_STONE);
        fill(-12, g, -6, -7, g, 8, Material.SMOOTH_STONE);
        fill(7, g, -6, 12, g, 8, Material.SMOOTH_STONE);
        // inner guard rail around the pit
        fill(-6, y, -6, -6, y + 1, 6, Material.COBBLESTONE_WALL);
        fill(6, y, -6, 6, y + 1, 6, Material.COBBLESTONE_WALL);
        fill(-6, y, -6, 6, y + 1, -6, Material.COBBLESTONE_WALL);
        fill(-6, y, 6, 6, y + 1, 6, Material.COBBLESTONE_WALL);
        fill(-2, y, -6, 2, y + 1, -6, Material.AIR);
        fill(-2, y, 6, 2, y + 1, 6, Material.AIR);
        // outer parapet with gates
        fill(-12, y, -10, -12, y + 1, 12, Material.STONE_BRICKS);
        fill(12, y, -10, 12, y + 1, 12, Material.STONE_BRICKS);
        fill(-12, y, -10, 12, y + 1, -10, Material.STONE_BRICKS);
        fill(-12, y, 12, 12, y + 1, 12, Material.STONE_BRICKS);
        fill(-3, y, -10, 3, y + 1, -10, Material.AIR);
        fill(-3, y, 12, 3, y + 1, 12, Material.AIR);
        fill(-12, y, -3, -12, y + 1, 3, Material.AIR);
        fill(12, y, -3, 12, y + 1, 3, Material.AIR);
        // canopy
        for (int cx : new int[]{-12, 12}) for (int cz : new int[]{-10, 12}) {
            fill(cx, y, cz, cx, y + 6, cz, Material.OAK_LOG);
        }
        fill(-12, y + 7, -10, 12, y + 7, -10, Material.DEEPSLATE_TILES);
        fill(-12, y + 7, 12, 12, y + 7, 12, Material.DEEPSLATE_TILES);
        fill(-12, y + 7, -10, -12, y + 7, 12, Material.DEEPSLATE_TILES);
        fill(12, y + 7, -10, 12, y + 7, 12, Material.DEEPSLATE_TILES);
        for (int cx : new int[]{-12, 12}) for (int cz : new int[]{-10, 12}) {
            fill(cx, y + 7, cz, cx, y + 7, cz, Material.LANTERN); // after the canopy so it is not overwritten
        }
        // shop counter and shelves on the east ring
        fill(8, y, -4, 8, y, 4, Material.POLISHED_BLACKSTONE);
        fill(8, y + 1, -4, 8, y + 1, 4, Material.OAK_SLAB);
        fill(9, y, -4, 9, y + 1, -4, Material.BARREL);
        fill(9, y, 4, 9, y + 1, 4, Material.BARREL);
        fill(9, y + 2, 0, 9, y + 2, 0, Material.SEA_LANTERN);
        // short western flank route around the shop
        fill(-18, g, -12, -13, g, 10, Material.SMOOTH_STONE);
        fill(-18, y, -12, -18, y, 10, Material.IRON_BARS);
        fill(-18, y, -12, -13, y, -12, Material.IRON_BARS);
        fill(-18, y, 10, -13, y, 10, Material.IRON_BARS);
        fill(-16, y, 3, -15, y, 4, Material.BARREL);

        // ---- South concourse ----
        fill(-50, g, 13, 50, g, 29, Material.STONE_BRICKS);
        fill(-32, g, 15, 32, g, 28, Material.SMOOTH_STONE);
        fill(-8, g, 13, 8, g, 29, Material.POLISHED_ANDESITE);
        // ticket barrier: continuous iron rail with three gate gaps
        fill(-50, y, 18, 50, y + 1, 18, Material.IRON_BARS);
        for (int x : new int[]{-7, -4, -2, 1, 4, 7}) fill(x, y, 18, x, y + 2, 18, Material.STONE_BRICKS);
        fill(-6, y, 18, -5, y + 1, 18, Material.AIR); // west gate
        fill(-1, y, 18, 0, y + 1, 18, Material.AIR);  // centre gate
        fill(5, y, 18, 6, y + 1, 18, Material.AIR);   // east gate
        for (int x : new int[]{-8, 8}) { // ticket machines beside the gates
            fill(x, y, 18, x, y, 18, Material.IRON_BLOCK);
            fill(x, y + 1, 18, x, y + 1, 18, Material.OAK_PLANKS);
            fill(x, y + 2, 18, x, y + 2, 18, Material.GRAY_STAINED_GLASS_PANE);
        }
        fill(-2, y + 3, 18, 1, y + 3, 18, Material.OAK_PLANKS); // sign over the centre gate
        fill(0, y + 4, 18, 0, y + 4, 18, Material.LANTERN);
        for (int x = -28; x <= 28; x += 14) {
            fill(x, y, 24, x + 2, y, 25, Material.STONE_BRICKS);
            fill(x, y + 1, 24, x + 2, y + 1, 25, Material.OAK_LEAVES);
        }
        fill(-30, y, 14, -28, y, 15, Material.OAK_SLAB);
        fill(28, y, 14, 30, y, 15, Material.OAK_SLAB);
        // concourse dressing: benches, a sign wall and a lamp
        for (int z : new int[]{14, 22, 28}) {
            fill(-44, y, z, -43, y, z, Material.OAK_FENCE);
            fill(-44, y + 1, z, -43, y + 1, z, Material.OAK_SLAB);
            fill(43, y, z, 44, y, z, Material.OAK_FENCE);
            fill(43, y + 1, z, 44, y + 1, z, Material.OAK_SLAB);
        }
        fill(-49, y + 2, 22, -49, y + 5, 26, Material.STONE_BRICKS);
        fill(-48, y + 3, 22, -48, y + 4, 26, Material.OAK_PLANKS);
        fill(-48, y + 6, 24, -48, y + 6, 24, Material.LANTERN);
        // south wall with exit arch
        fill(minX, y, maxZ, maxX, ceil - 1, maxZ, Material.DEEPSLATE_BRICKS);
        fill(minX, y, maxZ, maxX, y + 3, maxZ, Material.BLACKSTONE);
        fill(minX, y, maxZ - 1, maxX, ceil - 1, maxZ - 1, Material.STONE_BRICKS);
        fill(-6, y, maxZ - 1, 6, y + 5, maxZ - 1, Material.AIR);
        fill(-6, y, maxZ, 6, y + 5, maxZ, Material.AIR); // arch through the wall
        // dark passage beyond the arch so the south exit reads as a way out
        fill(-6, y, maxZ, 6, y + 5, maxZ + 3, Material.AIR);
        fill(-6, g, maxZ, 6, g, maxZ + 3, Material.DEEPSLATE_TILES);
        fill(-7, y, maxZ, -7, y + 6, maxZ + 3, Material.DEEPSLATE_BRICKS);
        fill(7, y, maxZ, 7, y + 6, maxZ + 3, Material.DEEPSLATE_BRICKS);
        fill(-7, y + 6, maxZ, 7, y + 6, maxZ + 3, Material.DEEPSLATE_TILES);
        fill(-7, y, maxZ + 4, 7, y + 6, maxZ + 4, Material.DEEPSLATE_TILES); // dead end
        fill(0, y + 3, maxZ + 2, 0, y + 3, maxZ + 2, Material.LANTERN);
        fill(-8, y, maxZ - 1, -8, y + 6, maxZ - 1, Material.DEEPSLATE_TILES);
        fill(8, y, maxZ - 1, 8, y + 6, maxZ - 1, Material.DEEPSLATE_TILES);
        fill(-8, y + 6, maxZ - 1, 8, y + 6, maxZ - 1, Material.DEEPSLATE_TILES);
        fill(-20, y + 2, maxZ - 1, -10, y + 2, maxZ - 1, Material.DEEPSLATE_TILES);
        fill(10, y + 2, maxZ - 1, 20, y + 2, maxZ - 1, Material.DEEPSLATE_TILES);
        // header beam over the exit arch, lantern hanging inside it
        fill(-8, y + 7, maxZ - 1, 8, y + 8, maxZ - 1, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(0, y + 4, maxZ - 1, 0, y + 4, maxZ - 1, Material.LANTERN);

        // ---- Flank rooms ----
        for (int s : new int[]{-1, 1}) {
            for (int z0 : new int[]{-112, -52}) {
                int x0 = s * 46, x1 = s * 32;
                fill(x0, y, z0, x0, y + 3, z0 + 15, Material.COBBLESTONE);
                fill(x0, y, z0, x1, y + 3, z0, Material.COBBLESTONE);
                fill(x0, y, z0 + 15, x1, y + 3, z0 + 15, Material.COBBLESTONE);
                fill(x1, y, z0, x1, y + 3, z0 + 5, Material.COBBLESTONE);
                fill(x1, y, z0 + 10, x1, y + 3, z0 + 15, Material.COBBLESTONE);
                fill(x0, y + 4, z0, x1, y + 4, z0 + 15, Material.MOSSY_STONE_BRICKS);
                fill(x1, y + 3, z0 + 6, x1, y + 3, z0 + 9, Material.STONE_BRICK_SLAB);
                int px = x0 - s * 2, px2 = x1 + s * 3;
                fill(px, y, z0 + 2, px, y + 1, z0 + 4, Material.BARREL);
                fill(px, y, z0 + 12, px, y, z0 + 12, Material.CAULDRON);
                fill(px, y + 3, z0 + 2, px, y + 3, z0 + 2, Material.COBWEB);
                fill(px2, y + 3, z0 + 7, px2, y + 3, z0 + 7, Material.SEA_LANTERN);
                fill(x1 + s * 2, y, z0 + 6, x1 + s * 5, y, z0 + 9, Material.COBBLESTONE_SLAB);
            }
        }

        // ---- Right catwalk ----
        for (int i = 0; i < 5; i++) fill(30, y + i, -45 + i, 31, y + i, -45 + i, Material.STONE_BRICKS);
        fill(30, y + 5, -40, 31, y + 5, 7, Material.OAK_SLAB);
        for (int z = -40; z <= 7; z += 11) {
            fill(30, y, z, 30, y + 4, z, Material.OAK_LOG);
            fill(31, y, z, 31, y + 4, z, Material.OAK_LOG);
        }
        fill(31, y + 6, -40, 31, y + 6, 7, Material.OAK_FENCE);
        fill(30, y + 6, -39, 30, y + 6, 6, Material.OAK_FENCE);
        for (int i = 0; i < 5; i++) fill(30, y + 4 - i, 8 + i, 31, y + 4 - i, 8 + i, Material.STONE_BRICKS);
        fill(31, y + 7, -20, 31, y + 7, -20, Material.LANTERN);
        fill(31, y + 7, 0, 31, y + 7, 0, Material.LANTERN);

        // ---- Left balcony ----
        fill(-34, y + 5, 0, -31, y + 5, 4, Material.OAK_SLAB);
        fill(-34, y + 6, 4, -31, y + 6, 4, Material.OAK_FENCE);
        fill(-34, y + 6, 0, -34, y + 6, 4, Material.OAK_FENCE);
        fill(-34, y, 0, -34, y + 4, 0, Material.OAK_LOG);
        fill(-34, y, 4, -34, y + 4, 4, Material.OAK_LOG);
        for (int i = 0; i < 5; i++) fill(-31, y + i, -1 + i, -31, y + i, -1 + i, Material.STONE_BRICKS);

        // ---- Long platform dressing: benches, conduits, signs, stores and a fire point ----
        for (int z : new int[]{-104, -74, -44}) {
            fill(-44, y, z, -43, y, z, Material.OAK_FENCE);
            fill(-44, y + 1, z, -43, y + 1, z, Material.OAK_SLAB);
            fill(43, y, z, 44, y, z, Material.OAK_FENCE);
            fill(43, y + 1, z, 44, y + 1, z, Material.OAK_SLAB);
        }
        for (int z = minZ + 6; z <= -12; z += 12) { // wall conduits
            fill(-47, y + 1, z, -47, y + 3, z, Material.OXIDIZED_COPPER);
            fill(47, y + 1, z, 47, y + 3, z, Material.WEATHERED_COPPER);
            fill(-47, y + 3, z, -47, y + 3, z + 1, Material.WEATHERED_COPPER);
            fill(47, y + 3, z, 47, y + 3, z + 1, Material.OXIDIZED_COPPER);
        }
        for (int z : new int[]{-145, -47}) { // station-name panels, clear of the wall lanterns
            fill(-49, y + 3, z, -49, y + 5, z + 4, Material.OAK_PLANKS);
            fill(-48, y + 4, z + 2, -48, y + 4, z + 2, Material.LANTERN);
            fill(49, y + 3, z, 49, y + 5, z + 4, Material.OAK_PLANKS);
            fill(48, y + 4, z + 2, 48, y + 4, z + 2, Material.LANTERN);
        }
        fill(-46, y, -130, -45, y + 1, -129, Material.OAK_PLANKS);
        fill(-46, y, -70, -46, y, -70, Material.BARREL);
        fill(45, y, -100, 46, y + 1, -99, Material.OAK_PLANKS);
        fill(46, y, -50, 46, y, -50, Material.BARREL);
        fill(-40, y, -84, -38, y, -82, Material.COBBLESTONE); // fire point
        fill(-39, y + 1, -83, -39, y + 2, -83, Material.OAK_LOG);
        fill(-39, y + 3, -83, -39, y + 3, -83, Material.GRAY_CONCRETE);
        fill(-38, y + 1, -82, -38, y + 1, -82, Material.LANTERN);

        // ---- Sparse but readable lighting ----
        for (int z = -150; z <= -20; z += 36) { // hanging soul lanterns
            for (int x : new int[]{-40, -20, 20, 40}) {
                fill(x, 108, z, x, 111, z, Material.IRON_CHAIN);
                fill(x, 107, z, x, 107, z, Material.SOUL_LANTERN);
            }
        }
        for (int z = -150; z <= 20; z += 24) { // wall lanterns down the hall
            fill(-49, y + 4, z, -49, y + 4, z, Material.LANTERN);
            fill(49, y + 4, z, 49, y + 4, z, Material.LANTERN);
        }
        // warm pool in the shop ring
        fill(-8, y + 7, -10, -6, y + 7, -10, Material.SHROOMLIGHT);
        fill(6, y + 7, -10, 8, y + 7, -10, Material.SHROOMLIGHT);
        fill(-8, y + 7, 12, -6, y + 7, 12, Material.SHROOMLIGHT);
        fill(6, y + 7, 12, 8, y + 7, 12, Material.SHROOMLIGHT);
        fill(-12, y + 2, -10, -12, y + 2, -10, Material.LANTERN);
        fill(12, y + 2, -10, 12, y + 2, -10, Material.LANTERN);
        fill(-12, y + 2, 12, -12, y + 2, 12, Material.LANTERN);
        fill(12, y + 2, 12, 12, y + 2, 12, Material.LANTERN);
        fill(8, y + 2, -2, 8, y + 2, -2, Material.LANTERN);
        fill(8, y + 2, 2, 8, y + 2, 2, Material.LANTERN);
        // concourse lamps
        for (int x : new int[]{-30, 30}) for (int z : new int[]{20, 26}) {
            fill(x, y, z, x, y, z, Material.STONE_BRICKS);
            fill(x, y + 1, z, x, y + 1, z, Material.LANTERN);
        }

        // ---- Atmosphere: sparse lights, debris, stacked rails ----
        for (int z = -152; z <= -20; z += 28) {
            fill(-15, g, z, -15, g, z, Material.SEA_LANTERN);
            fill(15, g, z, 15, g, z, Material.SEA_LANTERN);
        }
        for (int z : new int[]{-64, -44, -24}) {
            fill(-13, y, z, -13, y, z, Material.OAK_FENCE);
            fill(-13, y, z + 2, -13, y, z + 2, Material.OAK_FENCE);
            fill(-13, y + 1, z, -13, y + 1, z + 2, Material.OAK_SLAB);
            fill(13, y, z, 13, y, z, Material.OAK_FENCE);
            fill(13, y, z + 2, 13, y, z + 2, Material.OAK_FENCE);
            fill(13, y + 1, z, 13, y + 1, z + 2, Material.OAK_SLAB);
        }
        fill(-49, y, -60, -47, y + 1, -58, Material.IRON_BLOCK); // wall-mounted kiosks
        fill(-46, y, -59, -46, y, -59, Material.GRAY_STAINED_GLASS_PANE);
        fill(47, y, -100, 49, y + 1, -98, Material.IRON_BLOCK);
        fill(46, y, -99, 46, y, -99, Material.GRAY_STAINED_GLASS_PANE);
        for (int z : new int[]{-146, -100, -70, -36, 20}) {
            fill(-30, y, z, -30, y, z, Material.BARREL);
            fill(30, y, z, 30, y, z, Material.SHULKER_BOX);
        }
        fill(-40, y, -130, -38, y, -128, Material.COBBLESTONE);
        fill(38, y, -30, 40, y, -28, Material.MOSSY_COBBLESTONE);
        fill(-24, y, minZ + 3, -22, y, minZ + 5, Material.COBBLESTONE);
        fill(-23, y + 1, minZ + 4, -23, y + 1, minZ + 4, Material.COBBLESTONE_SLAB);
        fill(-25, y, minZ + 4, -25, y, minZ + 4, Material.COBWEB);
        fill(22, y, minZ + 3, 24, y, minZ + 5, Material.COBBLESTONE);
        fill(23, y + 1, minZ + 4, 23, y + 1, minZ + 4, Material.COBBLESTONE_SLAB);
        fill(25, y, minZ + 4, 25, y, minZ + 4, Material.COBWEB);
        fill(-6, t + 3, -130, -6, t + 3, -130, Material.COBWEB);
        fill(6, t + 3, -80, 6, t + 3, -80, Material.COBWEB);
        fill(-6, t + 3, -40, -6, t + 3, -40, Material.COBWEB);
        fill(-30, y + 3, -110, -30, y + 3, -110, Material.COBWEB);
        fill(-12, g, -80, -11, g, -78, Material.CRACKED_STONE_BRICKS);
        fill(11, g, -30, 12, g, -28, Material.CRACKED_STONE_BRICKS);
        fill(-11, g, -140, -9, g, -138, Material.MOSSY_STONE_BRICKS);
        fill(9, g, -120, 11, g, -118, Material.MOSSY_STONE_BRICKS);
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
