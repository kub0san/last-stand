package dev.laststand.game;

import dev.laststand.arena.Arena;
import dev.laststand.core.Match;
import dev.laststand.core.Wave;
import dev.laststand.store.StateStore;
import dev.laststand.zombie.*;
import java.util.*;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Runs one match on the one arena. Main thread only. */
public final class Game implements ZombieHooks {
    private final Plugin plugin;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final StateStore store;
    private final Match match;
    private final Location playerSpawn;
    private final Map<UUID, Participant> players = new LinkedHashMap<>();
    private final Set<UUID> ready = new HashSet<>();
    private final Deque<ZombieType> queue = new ArrayDeque<>();
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
    private final int shopHit, maxAlive, reviveSeconds, bleedSeconds;
    private final int glowSeconds, removeSeconds, backstopSeconds;
    private BukkitTask task;
    private double healthMultiplier = 1;
    private int sinceAllSpawned, endingIn;
    private boolean dryRun;

    public Game(Plugin plugin, Arena arena, ZombieSpawner zombies, StateStore store) {
        this.plugin = plugin;
        this.arena = arena;
        this.zombies = zombies;
        this.store = store;
        var cfg = plugin.getConfig();
        match = new Match(cfg.getInt("match.nights", 15), cfg.getInt("match.day-seconds", 60),
                cfg.getInt("match.shop-health", 1000));
        shopHit = cfg.getInt("match.shop-hit", 5);
        maxAlive = cfg.getInt("match.max-alive", 30);
        reviveSeconds = cfg.getInt("match.revive-seconds", 5);
        bleedSeconds = cfg.getInt("match.bleed-seconds", 30);
        glowSeconds = cfg.getInt("stragglers.glow-seconds", 45);
        removeSeconds = cfg.getInt("stragglers.remove-seconds", 90);
        backstopSeconds = cfg.getInt("stragglers.backstop-seconds", 480);
        List<Integer> p = cfg.getIntegerList("player-spawn");
        if (p.size() != 3) throw new IllegalStateException("config: player-spawn needs [x, y, z]");
        playerSpawn = new Location(arena.world(), p.get(0) + 0.5, p.get(1), p.get(2) + 0.5);
    }

    public Match match() { return match; }
    Participant participant(Player p) { return players.get(p.getUniqueId()); }
    Location playerSpawn() { return playerSpawn.clone(); }

    // ---- lobby ----

    public boolean join(Player player) {
        if (players.containsKey(player.getUniqueId())) return false;
        // State left by a crash: give it back before the normal join flow saves it again.
        restoreLeftover(player);
        Participant p = new Participant(player, store);
        players.put(player.getUniqueId(), p);
        if (match.running()) {
            enter(p);
            // Late joiners wait for dawn so they cannot be used as a free revive.
            p.give(kit(true));
            if (match.phase() == Match.Phase.NIGHT) p.out();
        }
        return true;
    }

    /** Gives back state left by a crash. The entry is removed only when it was applied. */
    public void restoreLeftover(Player player) {
        StateStore.SavedPlayer leftover = store.player(player.getUniqueId());
        if (leftover == null) return;
        if (StateStore.apply(player, leftover)) store.removePlayer(player.getUniqueId());
    }

    public boolean leave(Player player) {
        Participant p = players.remove(player.getUniqueId());
        ready.remove(player.getUniqueId());
        if (p == null) return false;
        player.hideBossBar(bar);
        if (match.phase() != Match.Phase.LOBBY) p.restore();
        // The only unready player left: skip the day instead of waiting out the clock.
        if (match.phase() == Match.Phase.DAY && standingCount() > 0 && readyCount() >= standingCount()) {
            announce("Everyone is ready", "Skipping to night");
            match.skipDay();
        }
        return true;
    }

    /** Toggles ready-to-skip for the current day. */
    public String ready(Player player) {
        if (match.phase() != Match.Phase.DAY) return "Not during the day";
        Participant p = players.get(player.getUniqueId());
        if (p == null) return "Join first";
        if (p.state != Participant.State.STANDING) return "Only standing players can ready";
        if (!ready.add(player.getUniqueId())) ready.remove(player.getUniqueId());
        int total = standingCount(), count = readyCount();
        player.sendActionBar(Component.text("Ready " + count + "/" + total));
        if (total > 0 && count >= total) {
            announce("Everyone is ready", "Skipping to night");
            match.skipDay();
        }
        updateBar();
        return "Ready " + count + "/" + total;
    }

    /** @param dry run without players, for console testing */
    public String start(boolean dry) {
        if (match.phase() != Match.Phase.LOBBY) return "A match is already running";
        if (players.isEmpty() && !dry) return "Nobody has joined";
        if (arena.world().getDifficulty() == Difficulty.PEACEFUL) return "Difficulty is peaceful";
        dryRun = dry;
        zombies.clear();
        arena.removePlaced();
        match.start();
        ready.clear();
        players.values().forEach(this::enter);
        players.values().forEach(p -> p.give(kit(true)));
        arena.world().setTime(1000);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20, 20);
        announce("Night 1 is coming", "Build your defenses");
        return "Match started";
    }

    private void enter(Participant p) {
        p.save();
        p.stand(playerSpawn, 20);
        p.player.showBossBar(bar);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        zombies.clear();
        queue.clear();
        ready.clear();
        if (match.phase() != Match.Phase.LOBBY) {
            players.values().forEach(p -> {
                p.player.hideBossBar(bar);
                p.restore();
            });
        }
        players.clear();
        arena.removePlaced();
        match.reset();
        endingIn = 0;
    }

    // ---- loop ----

    private void second() {
        if (endingIn > 0) {
            if (--endingIn == 0) stop();
            return;
        }
        tickDowned();
        int alive = zombies.alive().size();
        if (match.phase() == Match.Phase.NIGHT) {
            if (!queue.isEmpty()) {
                // Spawn faster for bigger teams so nights stay about as long.
                for (int i = 0; i < 1 + players.size() / 4 && !queue.isEmpty() && alive < maxAlive; i++, alive++) {
                    zombies.spawn(queue.poll(), healthMultiplier);
                }
            } else {
                sinceAllSpawned++;
                for (Zombie z : zombies.alive()) {
                    long idle = zombies.idleTicks(z);
                    if (idle >= removeSeconds * 20L) {
                        z.remove(); // only the straggler, not a zombie still breaking a wall
                    } else if (idle >= glowSeconds * 20L) {
                        z.setGlowing(true);
                    }
                }
                if (sinceAllSpawned >= backstopSeconds) {
                    zombies.clear(); // backstop for a whole wave that can never finish
                }
                alive = zombies.alive().size();
            }
        }
        int standing = dryRun ? 1
                : (int) players.values().stream().filter(p -> p.state == Participant.State.STANDING).count();

        switch (match.second(standing, queue.isEmpty() && alive == 0)) {
            case NIGHT_STARTED -> startNight();
            case DAY_STARTED -> startDay();
            case WON -> end("You survived", "All nights cleared");
            case LOST -> end("Game over", match.shop() <= 0 ? "The shop was destroyed" : "The team went down");
            case NONE -> {}
        }
        updateBar();
    }

    private void startNight() {
        Wave wave = Wave.of(match.night(), players.size());
        List<ZombieType> list = new ArrayList<>(Collections.nCopies(wave.walkers(), ZombieType.WALKER));
        list.addAll(Collections.nCopies(wave.climbers(), ZombieType.CLIMBER));
        Collections.shuffle(list);
        queue.clear();
        queue.addAll(list);
        healthMultiplier = wave.healthMultiplier();
        sinceAllSpawned = 0;
        ready.clear();
        arena.world().setTime(18000);
        announce("Night " + match.night(), wave.total() + " zombies");
    }

    private void startDay() {
        arena.world().setTime(1000);
        ready.clear();
        for (Participant p : players.values()) {
            if (p.state != Participant.State.STANDING) p.stand(playerSpawn, 20);
            p.heal();
            p.give(kit(false));
        }
        announce("Dawn", "Night " + match.night() + " is next");
    }

    private void end(String title, String subtitle) {
        zombies.clear();
        queue.clear();
        announce(title, subtitle);
        endingIn = 10;
    }

    /** Temporary supplies until the shop exists. */
    private List<ItemStack> kit(boolean first) {
        List<ItemStack> items = new ArrayList<>();
        if (first) {
            items.add(new ItemStack(Material.STONE_SWORD));
            items.add(new ItemStack(Material.BOW));
        }
        items.add(new ItemStack(Material.ARROW, 32));
        items.add(new ItemStack(Material.OAK_PLANKS, first ? 32 : 16));
        items.add(new ItemStack(Material.BREAD, first ? 8 : 4));
        return items;
    }

    private void tickDowned() {
        for (Participant p : players.values()) {
            if (p.state != Participant.State.DOWNED) continue;
            Participant helper = players.values().stream()
                    .filter(o -> o.state == Participant.State.STANDING && o.player.isSneaking()
                            && o.player.getWorld().equals(p.player.getWorld())
                            && o.player.getLocation().distanceSquared(p.player.getLocation()) <= 4)
                    .findFirst().orElse(null);
            if (helper != null) {
                p.reviveProgress++;
                Component msg = Component.text("Reviving " + p.reviveProgress + "/" + reviveSeconds);
                helper.player.sendActionBar(msg);
                p.player.sendActionBar(msg);
                if (p.reviveProgress >= reviveSeconds) p.stand(p.player.getLocation(), 8);
            } else {
                p.reviveProgress = 0;
                p.player.sendActionBar(Component.text("Down! " + p.bleedLeft + "s"));
                if (--p.bleedLeft <= 0) p.out();
            }
        }
    }

    void down(Participant p) {
        p.down(bleedSeconds);
        players.values().forEach(o -> o.player.sendMessage(Component.text(
                p.player.getName() + " is down. Sneak next to them to revive.")));
    }

    private void updateBar() {
        String text = switch (match.phase()) {
            case DAY -> "Day: night " + match.night() + "/" + match.nights() + " in " + match.dayLeft() + "s"
                    + " | Ready " + readyCount() + "/" + standingCount();
            case NIGHT -> "Night " + match.night() + ": " + (queue.size() + zombies.alive().size()) + " zombies";
            default -> "Match over";
        };
        bar.name(Component.text(text + " | Shop " + match.shop()));
        bar.progress(Math.clamp((float) match.shop() / match.shopMax(), 0f, 1f));
    }

    private int standingCount() {
        return dryRun ? 1
                : (int) players.values().stream().filter(p -> p.state == Participant.State.STANDING).count();
    }

    private int readyCount() {
        return (int) players.values().stream()
                .filter(p -> p.state == Participant.State.STANDING && ready.contains(p.player.getUniqueId())).count();
    }

    private void announce(String title, String subtitle) {
        Title t = Title.title(Component.text(title), Component.text(subtitle));
        players.values().forEach(p -> p.player.showTitle(t));
        plugin.getLogger().info(title + ": " + subtitle);
    }

    public boolean mayEdit(Player player) {
        if (match.phase() == Match.Phase.LOBBY) return true;
        Participant p = participant(player);
        return p != null && p.state == Participant.State.STANDING && match.phase() == Match.Phase.DAY;
    }

    @Override
    public boolean canTarget(Player player) {
        if (match.phase() == Match.Phase.LOBBY) return true;
        Participant p = participant(player);
        return p != null && p.state == Participant.State.STANDING;
    }

    @Override
    public void hitShop() { match.damageShop(shopHit); }

    static void setAttribute(Player player, Attribute attribute, double value) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }
}
