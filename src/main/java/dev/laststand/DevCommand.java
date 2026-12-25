package dev.laststand;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.CommandArgs;
import dev.laststand.core.HelpTopic;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.game.Game;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapDefinition.SpawnSurface;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapWorldManager;
import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import java.io.File;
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
import org.bukkit.plugin.java.JavaPlugin;

/** Dev/admin commands. Map presets removed; maps are data-driven (maps/<id>/map.yml). */
final class DevCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN = "laststand.admin";
    private static final List<String> BLOCK_NAMES = Arrays.stream(Material.values())
            .filter(Material::isBlock)
            .map(m -> m.name().toLowerCase(Locale.ROOT))
            .toList();

    private final Arena arena;
    private final ZombieSpawner zombies;
    private final Game game;
    private final MapRegistry registry;
    private final MapWorldManager worlds;
    private final MapLifecycle lifecycle;
    private final JavaPlugin plugin;
    private final AmmoBox ammoBox;
    private final Map<String, Subcommand> subs = new LinkedHashMap<>();

    DevCommand(Arena arena, ZombieSpawner zombies, Game game, MapRegistry registry,
               MapWorldManager worlds, MapLifecycle lifecycle, JavaPlugin plugin, AmmoBox ammoBox) {
        this.ammoBox = ammoBox;
        this.arena = arena;
        this.zombies = zombies;
        this.game = game;
        this.registry = registry;
        this.worlds = worlds;
        this.lifecycle = lifecycle;
        this.plugin = plugin;
        registerSubcommands();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null) {
            if (!sender.hasPermission(ADMIN)) { sender.sendMessage("No permission"); return true; }
            return false;
        }
        if (sub.permission() != null && !sender.hasPermission(sub.permission())) { sender.sendMessage("No permission"); return true; }
        if (sub.lobbyOnly() && game.match().phase() != Match.Phase.LOBBY) { sender.sendMessage("Stop the match first"); return true; }
        try { sub.handler().run(sender, args); }
        catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) { sender.sendMessage("usage: " + sub.usage()); }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return CommandArgs.matching(visibleNames(sender), args[0]);
        Subcommand sub = subs.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null || (sub.permission() != null && !sender.hasPermission(sub.permission()))) return List.of();
        return sub.completer().complete(sender, args);
    }

    private List<String> visibleNames(CommandSender sender) {
        return subs.values().stream()
                .filter(s -> s.permission() == null || sender.hasPermission(s.permission()))
                .map(Subcommand::name).toList();
    }

    private void register(Subcommand sub) { subs.put(sub.name(), sub); }

    private void registerSubcommands() {
        register(new Subcommand("join", null, "/laststand join", "Join the match", false, false,
                (s, a) -> { if (!(s instanceof Player p)) s.sendMessage("Players only"); else s.sendMessage(game.join(p) ? "Done: join" : "Nothing to do"); },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("leave", null, "/laststand leave", "Leave the match", false, false,
                (s, a) -> { if (!(s instanceof Player p)) s.sendMessage("Players only"); else s.sendMessage(game.leave(p) ? "Done: leave" : "Nothing to do"); },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("ready", null, "/laststand ready", "Toggle ready to skip the rest of the day", false, false,
                (s, a) -> { if (!(s instanceof Player p)) s.sendMessage("Players only"); else s.sendMessage(game.ready(p)); },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("advancements", null, "/laststand advancements", "Open your advancement progress", false, false,
                (s, a) -> { if (s instanceof Player p) game.openAdvancements(p); else s.sendMessage("Players only"); },
                Subcommand.NO_COMPLETION));
        register(new Subcommand("start", ADMIN, "/laststand start [dry]", "Start a match; dry runs without players", false, false,
                (s, a) -> s.sendMessage(game.start(a.length > 1 && a[1].equalsIgnoreCase("dry"))),
                (s, a) -> a.length == 2 ? CommandArgs.matching(List.of("dry"), a[1]) : List.of()));
        register(new Subcommand("stop", ADMIN, "/laststand stop", "Stop the current match", false, false,
                (s, a) -> game.stop(), Subcommand.NO_COMPLETION));
        register(new Subcommand("skip", ADMIN, "/laststand skip", "Skip the current day", false, false,
                (s, a) -> game.match().skipDay(), Subcommand.NO_COMPLETION));
        register(new Subcommand("spawn", ADMIN, "/laststand spawn <type> [count]", "Spawn zombies", false, false,
                (s, a) -> {
                    ZombieType type = CommandArgs.enumAt(ZombieType.class, a, 1);
                    int count = a.length > 2 ? Math.clamp(CommandArgs.intAt(a, 2), 1, 50) : 1;
                    for (int i = 0; i < count; i++) zombies.spawn(type, 1);
                    s.sendMessage("Spawned " + count + " " + type);
                },
                (s, a) -> switch (a.length) {
                    case 2 -> CommandArgs.matching(CommandArgs.names(ZombieType.values()), a[1]);
                    case 3 -> CommandArgs.matching(List.of("1", "5", "10", "25", "50"), a[2]);
                    default -> List.of();
                }));
        register(new Subcommand("modifier", ADMIN, "/laststand modifier <none|fog|swarm|climbers>", "Force tonight's night modifier", false, false,
                (s, a) -> s.sendMessage(game.forceModifier(CommandArgs.enumAt(Modifier.class, a, 1))),
                (s, a) -> a.length == 2 ? CommandArgs.matching(CommandArgs.names(Modifier.values()), a[1]) : List.of()));
        register(new Subcommand("status", ADMIN, "/laststand status", "Show match and world state", false, false,
                (s, a) -> {
                    var m = game.match();
                    s.sendMessage("phase=" + m.phase() + " night=" + m.night() + " shop=" + m.shop());
                    s.sendMessage("map=" + arena.definition().id() + " world=" + arena.world().getName());
                    s.sendMessage("placed=" + arena.placed().size() + " zombies=" + zombies.alive().size());
                    zombies.alive().forEach(z -> s.sendMessage(String.format(Locale.ROOT, "%s %.1f %.1f %.1f",
                            z.getName(), z.getX(), z.getY(), z.getZ())));
                }, Subcommand.NO_COMPLETION));
        register(new Subcommand("ammobox", ADMIN, "/laststand ammobox",
                "Show the ammo box stock and the map.yml lines for your position", false, false,
                (s, a) -> {
                    var def = arena.definition();
                    s.sendMessage("ammo=" + ammoBox.supply().units() + "/" + ammoBox.supply().capacity()
                            + " at=" + def.ammoBox() + " yaw=" + def.ammoBoxYaw());
                    if (s instanceof Player p) {
                        var l = p.getLocation();
                        float yaw = Math.floorMod(Math.round((l.getYaw() + 180) / 90f), 4) * 90f;
                        s.sendMessage("To move it here (the front will face behind you), put under objectives: in " + def.id()
                                + "/map.yml, then map reload and map select:");
                        s.sendMessage("  ammo-box: { at: [" + l.getBlockX() + ", " + l.getBlockY() + ", "
                                + l.getBlockZ() + "], yaw: " + yaw + " }");
                    }
                }, Subcommand.NO_COMPLETION));
        register(new Subcommand("clear", ADMIN, "/laststand clear", "Remove all live zombies", false, false,
                (s, a) -> zombies.clear(), Subcommand.NO_COMPLETION));
        register(new Subcommand("reset", ADMIN, "/laststand reset", "Remove zombies and placed blocks", true, false,
                (s, a) -> { zombies.clear(); arena.removePlaced(); sweepEntities(); s.sendMessage("Reset done"); }, Subcommand.NO_COMPLETION));
        register(new Subcommand("regenerate", ADMIN, "/laststand regenerate", "Restore active map from pristine source (or soft reset)", true, false,
                (s, a) -> s.sendMessage(lifecycle.regenerateActive()), Subcommand.NO_COMPLETION));
        register(new Subcommand("map", ADMIN, "/laststand map <list|info|select|reload|validate> ...", "Manage data-driven maps", false, false,
                this::mapCommand,
                (s, a) -> switch (a.length) {
                    case 2 -> CommandArgs.matching(List.of("list", "info", "select", "reload", "validate", "regenerate"), a[1]);
                    case 3 -> switch (a[1].toLowerCase(Locale.ROOT)) {
                        case "info", "select", "validate" -> CommandArgs.matching(registry.all().stream().map(MapDefinition::id).toList(), a[2]);
                        default -> List.of();
                    };
                    default -> List.of();
                }));
        register(new Subcommand("help", null, "/laststand help [topic]", "List what you can do", false, false,
                this::help,
                (s, a) -> a.length == 2 ? CommandArgs.matching(helpNames(s), a[1]) : List.of()));
    }

    private void mapCommand(CommandSender sender, String[] args) {
        if (args.length < 2) { sender.sendMessage("usage: /laststand map <list|info|select|reload|validate>"); return; }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> {
                if (registry.all().isEmpty()) { sender.sendMessage("No maps found in plugins/LastStand/maps"); return; }
                for (MapDefinition def : registry.all()) {
                    String marker = def.id().equals(registry.activeId()) ? " (active)" : "";
                    sender.sendMessage(def.id() + marker + " - " + def.displayName() + " world=" + def.worldName());
                }
            }
            case "info" -> {
                if (args.length < 3) { sender.sendMessage("usage: /laststand map info <id>"); return; }
                MapDefinition def = registry.get(args[2]);
                if (def == null) { sender.sendMessage("Unknown map: " + args[2]); return; }
                sender.sendMessage("id=" + def.id() + " name=" + def.displayName());
                sender.sendMessage("world=" + def.worldName() + " bounds=" + def.bounds().min() + " -> " + def.bounds().max());
                sender.sendMessage("core=" + def.core() + " playerSpawn=" + def.playerSpawn());
                sender.sendMessage("spawnGroups=" + def.spawnGroups().size() + " noBuild=" + def.noBuild().size() + " materials=" + def.buildMaterials().size());
            }
            case "regenerate" -> sender.sendMessage(lifecycle.regenerateActive());
            case "validate" -> {
                if (args.length < 3) { sender.sendMessage("usage: /laststand map validate <id>"); return; }
                try {
                    MapDefinition def = MapDefinition.load(new File(worlds.mapDir(args[2]), "map.yml"));
                    List<String> problems = validate(def);
                    if (problems.isEmpty()) sender.sendMessage("PASS: " + def.id());
                    else { sender.sendMessage("FAIL: " + def.id()); problems.forEach(p -> sender.sendMessage(" - " + p)); }
                } catch (Exception e) {
                    sender.sendMessage("FAIL: " + e.getMessage());
                }
            }
            case "reload" -> sender.sendMessage(lifecycle.reloadDefinitions());
            case "select" -> {
                if (args.length < 3) { sender.sendMessage("usage: /laststand map select <id>"); return; }
                sender.sendMessage(lifecycle.activate(args[2]));
            }
            default -> sender.sendMessage("usage: /laststand map <list|info|select|reload|validate>");
        }
    }

    private List<String> validate(MapDefinition def) {
        List<String> problems = new ArrayList<>();
        if (!def.bounds().contains(def.core())) problems.add("core is outside bounds");
        if (!def.bounds().contains(def.playerSpawn())) problems.add("player spawn is outside bounds");
        if (def.spawnGroups().isEmpty()) problems.add("no spawn groups");
        if (def.buildMaterials().isEmpty()) problems.add("no build materials");
        if (def.worldName() == null || def.worldName().isBlank()) problems.add("world name is missing");
        if (plugin.getServer().getWorlds() != null && !plugin.getServer().getWorlds().isEmpty()
                && def.worldName().equalsIgnoreCase(plugin.getServer().getWorlds().get(0).getName())) {
            problems.add("world name points at primary server world");
        }
        for (MapDefinition other : registry.all()) {
            if (!other.id().equals(def.id()) && other.worldName().equalsIgnoreCase(def.worldName())) {
                problems.add("world name conflicts with map " + other.id());
            }
        }
        for (var g : def.spawnGroups()) {
            if (g.locations().isEmpty()) problems.add("spawn group " + g.id() + " has no locations");
            if (g.weight() <= 0) problems.add("spawn group " + g.id() + " has invalid weight");
            for (var loc : g.locations()) {
                if (!def.bounds().contains(loc)) problems.add("spawn " + g.id() + " location outside bounds: " + loc);
            }
        }
        // runtime checks when world is loaded
        org.bukkit.World world = plugin.getServer().getWorld(def.worldName());
        if (world != null) {
            SpawnSurface surface = def.playerSurface();
            int py = surfaceY(world, def.playerSpawn().x(), def.playerSpawn().z(), def.playerSpawn().y(),
                    surface.maxDrop(), surface.maxRise(), surface.headroom());
            if (py == Integer.MIN_VALUE) problems.add("player spawn has no safe surface near configured Y");
            for (var g : def.spawnGroups()) {
                for (var loc : g.locations()) {
                    int y = surfaceY(world, loc.x(), loc.z(), loc.y(), g.maxDrop(), g.maxRise(), g.headroom());
                    if (y == Integer.MIN_VALUE) problems.add("spawn " + g.id() + " has no safe surface at " + loc);
                    else if (Math.abs(y - loc.y()) > g.tolerance()) problems.add("spawn " + g.id() + " surface Y " + y + " differs from configured Y " + loc.y() + " by more than tolerance " + g.tolerance());
                }
            }
        } else {
            problems.add("warning: world '" + def.worldName() + "' is not loaded; surface checks skipped");
        }
        return problems;
    }

    private int surfaceY(org.bukkit.World world, int x, int z, int startY, int maxDrop, int maxRise, int headroom) {
        java.util.function.IntPredicate solid = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.getType().isSolid() && !b.isLiquid();
        };
        java.util.function.IntPredicate clear = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.isPassable() && !b.isLiquid();
        };
        return dev.laststand.core.SpawnAnimation.ground(startY, Math.max(0, maxDrop), Math.max(0, maxRise), Math.max(1, headroom), solid, clear);
    }

    private void sweepEntities() {
        var b = arena.rules().arena();
        var box = new org.bukkit.util.BoundingBox(b.min().x(), b.min().y(), b.min().z(), b.max().x() + 1, b.max().y() + 1, b.max().z() + 1);
        for (var e : arena.world().getNearbyEntities(box)) {
            if (e instanceof Player) continue;
            if (e instanceof org.bukkit.entity.Item || e instanceof org.bukkit.entity.ExperienceOrb
                    || e instanceof org.bukkit.entity.Projectile || e instanceof org.bukkit.entity.TNTPrimed
                    || e instanceof org.bukkit.entity.FallingBlock || e instanceof org.bukkit.entity.AreaEffectCloud
                    || e instanceof org.bukkit.entity.EvokerFangs) e.remove();
        }
    }

    private List<String> helpNames(CommandSender sender) {
        boolean admin = sender.hasPermission(ADMIN);
        List<String> names = new ArrayList<>(HelpTopic.visible(admin).stream().map(HelpTopic::id).toList());
        names.addAll(visibleNames(sender));
        return names;
    }

    private void help(CommandSender sender, String[] args) {
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length < 2) {
            HelpTopic.visible(admin).forEach(t -> sender.sendMessage(t.id() + " - " + t.title()));
            sender.sendMessage("Use /laststand help <topic>");
            visibleNames(sender).forEach(name -> {
                Subcommand sub = subs.get(name);
                sender.sendMessage(sub.usage() + " - " + sub.summary());
            });
            return;
        }
        HelpTopic topic = HelpTopic.byName(args[1]);
        if (topic != null && (admin || !topic.admin())) { topic.lines().forEach(sender::sendMessage); return; }
        Subcommand sub = subs.get(args[1].toLowerCase(Locale.ROOT));
        if (sub != null && visibleNames(sender).contains(sub.name())) {
            sender.sendMessage(sub.usage() + " - " + sub.summary());
            return;
        }
        sender.sendMessage("No help for " + args[1]);
    }

    /** A subcommand: name, permission (null = everyone), usage/summary, lobby/map guards, handler, completer. */
    private record Subcommand(String name, String permission, String usage, String summary,
                              boolean lobbyOnly, boolean mapPresets, Handler handler, Completer completer) {
        static final Completer NO_COMPLETION = (s, a) -> List.of();
        @FunctionalInterface interface Handler { void run(CommandSender sender, String[] args); }
        @FunctionalInterface interface Completer { List<String> complete(CommandSender sender, String[] args); }
    }
}
