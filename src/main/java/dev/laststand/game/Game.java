package dev.laststand.game;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import io.papermc.paper.datacomponent.DataComponentTypes;
import dev.laststand.arena.BuildPieces;
import dev.laststand.core.BandageRules;
import dev.laststand.core.BindRules;
import dev.laststand.core.ConfigRules;
import dev.laststand.core.Criterion;
import dev.laststand.packet.outbound.AdvancementPacketSender;
import dev.laststand.core.FogRule;
import dev.laststand.core.HudLines;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.core.ReviveRule;
import dev.laststand.core.ResultsLines;
import dev.laststand.core.Rewards;
import dev.laststand.core.Rounds;
import dev.laststand.core.ShopRules;
import dev.laststand.core.SkyTime;
import dev.laststand.core.SpawnCurve;
import dev.laststand.core.Tips;
import dev.laststand.core.Wallet;
import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.ShopScreen;
import dev.laststand.core.Ownership;
import dev.laststand.core.UtilityType;
import dev.laststand.core.WaveDirector;
import dev.laststand.core.AssaultPlan;
import dev.laststand.core.AssaultGroup;
import dev.laststand.store.ProfileStore;
import dev.laststand.core.PerkRules;
import dev.laststand.core.PerkProgression;
import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import dev.laststand.game.PerkCatalogue;
import dev.laststand.game.PerkMenu;
import dev.laststand.game.PerkProfile;
import dev.laststand.store.StateStore;
import dev.laststand.utility.UtilityService;
import dev.laststand.weapon.Arsenal;
import dev.laststand.weapon.Flamethrower;
import dev.laststand.weapon.GrenadeLauncher;
import dev.laststand.weapon.HitscanGun;
import dev.laststand.weapon.Gun;
import dev.laststand.zombie.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Runs one match on the one arena. Main thread only. */
public final class Game implements ZombieHooks {
    private final Plugin plugin;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final StateStore store;
    private final LobbyService lobby;
    private final RecoveryCoordinator recovery;
    private final Match match;
    private final Map<UUID, Participant> players = new LinkedHashMap<>();
    /** Spawn point assigned to each participant for this match (respawned players keep theirs). */
    private final Map<UUID, Location> spawns = new HashMap<>();
    /** Mirrors players for netty threads: packet listeners must not read the main-thread map. */
    private final Set<UUID> participantIds = ConcurrentHashMap.newKeySet();
    private final Set<UUID> ready = new HashSet<>();
    private WaveDirector director;
    private final java.util.Queue<ZombieType> specialWalkerQueue = new java.util.LinkedList<>();
    private int assaultBreakLeft = 0;
    private int totalAssaults = 0;
    private int currentAssault = 0;
    private final Hud hud;
    private final Advancements advancements;
    private final FogVisuals fogVisuals;
    private int shopHit, maxAlive, reviveSeconds, bleedSeconds;
    private int glowSeconds, removeSeconds;
    private int interAssaultBreakSeconds;
    private int nightStartedAt;
    private final Random random = new Random();
    private BukkitTask task, skyTask, dawnClearTask;
    private double healthMultiplier = 1;
    private int bossesLeft, endingIn, heartbeatWait;
    private boolean dryRun;
    private Modifier modifier = Modifier.NONE;
    private final Wallet wallet = new Wallet();
    private final ProfileStore profiles;
    private boolean firstJoinTips, dawnTips;
    private int nightBonus, shopRange;
    private PerkProgression.XpRates xpRates;
    private int xpKillCap;
    private GrenadeLauncher grenade, m203;
    private Flamethrower flame;
    private HitscanGun m9, m1911, skorpion;
    private Arsenal arsenal;
    private AmmoBox ammoBox;
    /** Session-only results statistics, reset with every match. */
    private final Map<UUID, Integer> sessionKills = new HashMap<>();
    private final Map<UUID, Integer> sessionRevives = new HashMap<>();
    private int resultsSeconds;
    private BuildPieces buildPieces;
    private UtilityService utilities;
    private BandageHandler bandages;
    private boolean packAvailable = true;

    public Game(Plugin plugin, Arena arena, ZombieSpawner zombies, StateStore store,
                AdvancementPacketSender advancementPackets, FogVisuals fogVisuals, LobbyService lobby) {
        this.plugin = plugin;
        this.arena = arena;
        this.zombies = zombies;
        this.store = store;
        this.lobby = lobby;
        this.fogVisuals = fogVisuals;
        this.recovery = new RecoveryCoordinator(store, UUID.randomUUID().toString(), PlayerAttributes::restore);
        this.hud = new Hud(plugin);
        var cfg = plugin.getConfig();
        this.profiles = new ProfileStore(plugin);
        this.advancements = new Advancements(profiles, advancementPackets,
                cfg.getBoolean("advancements.enabled", true));
        firstJoinTips = cfg.getBoolean("instructions.first-join", true);
        dawnTips = cfg.getBoolean("instructions.dawn-tips", true);
        nightBonus = cfg.getInt("shop.night-bonus", 100);
        shopRange = cfg.getInt("shop.range", 12);
        xpRates = new PerkProgression.XpRates(
                cfg.getInt("perks.xp.participation", 40),
                cfg.getInt("perks.xp.per-night", 20),
                cfg.getInt("perks.xp.per-kill", 2),
                cfg.getInt("perks.xp.per-revive", 15),
                cfg.getInt("perks.xp.win", 100));
        xpKillCap = cfg.getInt("perks.xp.kill-cap", 100);
        zombies.bossScale(cfg.getDouble("boss.scale", 1.4));
        match = new Match(
                positiveCfg(cfg, "match.nights", 15),
                positiveCfg(cfg, "match.day-seconds", 300),
                positiveCfg(cfg, "match.shop-health", 1000),
                positiveCfg(cfg, "match.night-base-seconds", 60),
                nonNegativeCfg(cfg, "match.night-growth-seconds", 24),
                positiveCfg(cfg, "match.night-max-seconds", 400));
        shopHit = nonNegativeCfg(cfg, "match.shop-hit", 5);
        maxAlive = positiveCfg(cfg, "match.max-alive", 30);
        reviveSeconds = positiveCfg(cfg, "match.revive-seconds", 5);
        bleedSeconds = positiveCfg(cfg, "match.bleed-seconds", 30);
        glowSeconds = positiveCfg(cfg, "stragglers.glow-seconds", 45);
        removeSeconds = positiveCfg(cfg, "stragglers.remove-seconds", 90);
        interAssaultBreakSeconds = nonNegativeCfg(cfg, "match.inter-assault-break-seconds", 15);
        resultsSeconds = positiveCfg(cfg, "match.results-seconds", 10);
        // player spawn is derived from the active map definition
    }

    /**
     * Re-reads cached gameplay/HUD/perk tuning after {@code /laststand maps reload} has called
     * {@code reloadConfig()} (#118). The reload command is lobby-gated, so no match is running and
     * updating the {@link Match} timings is safe. Asset/network settings owned by other components
     * (resource-pack HTTP hosting, model loading) are not hot-reloaded and still need a restart.
     */
    public void reloadConfig() {
        var cfg = plugin.getConfig();
        firstJoinTips = cfg.getBoolean("instructions.first-join", true);
        dawnTips = cfg.getBoolean("instructions.dawn-tips", true);
        nightBonus = cfg.getInt("shop.night-bonus", 100);
        shopRange = cfg.getInt("shop.range", 12);
        xpRates = new PerkProgression.XpRates(
                cfg.getInt("perks.xp.participation", 40),
                cfg.getInt("perks.xp.per-night", 20),
                cfg.getInt("perks.xp.per-kill", 2),
                cfg.getInt("perks.xp.per-revive", 15),
                cfg.getInt("perks.xp.win", 100));
        xpKillCap = cfg.getInt("perks.xp.kill-cap", 100);
        shopHit = nonNegativeCfg(cfg, "match.shop-hit", 5);
        maxAlive = positiveCfg(cfg, "match.max-alive", 30);
        reviveSeconds = positiveCfg(cfg, "match.revive-seconds", 5);
        bleedSeconds = positiveCfg(cfg, "match.bleed-seconds", 30);
        glowSeconds = positiveCfg(cfg, "stragglers.glow-seconds", 45);
        removeSeconds = positiveCfg(cfg, "stragglers.remove-seconds", 90);
        interAssaultBreakSeconds = nonNegativeCfg(cfg, "match.inter-assault-break-seconds", 15);
        resultsSeconds = positiveCfg(cfg, "match.results-seconds", 10);
        match.configure(
                positiveCfg(cfg, "match.nights", 15),
                positiveCfg(cfg, "match.day-seconds", 300),
                positiveCfg(cfg, "match.shop-health", 1000),
                positiveCfg(cfg, "match.night-base-seconds", 60),
                nonNegativeCfg(cfg, "match.night-growth-seconds", 24),
                positiveCfg(cfg, "match.night-max-seconds", 400));
        hud.reload(cfg);
        zombies.bossScale(cfg.getDouble("boss.scale", 1.4));
        zombies.reloadConfig(cfg);
        if (utilities != null) utilities.reloadConfig(cfg);
        if (buildPieces != null) buildPieces.reloadConfig();
    }

    /** Reads a >=1 int config key, warning and falling back to the default when out of range (#134). */
    private int positiveCfg(org.bukkit.configuration.Configuration cfg, String path, int fallback) {
        int raw = cfg.getInt(path, fallback);
        int fixed = ConfigRules.positiveOr(raw, fallback);
        if (fixed != raw) {
            plugin.getLogger().warning("config " + path + "=" + raw + " is invalid (must be >= 1); using " + fixed);
        }
        return fixed;
    }

    /** Reads a >=0 int config key, warning and falling back when negative. */
    private int nonNegativeCfg(org.bukkit.configuration.Configuration cfg, String path, int fallback) {
        int raw = cfg.getInt(path, fallback);
        int fixed = ConfigRules.nonNegativeOr(raw, fallback);
        if (fixed != raw) {
            plugin.getLogger().warning("config " + path + "=" + raw + " is invalid (must be >= 0); using " + fixed);
        }
        return fixed;
    }

    public void weapons(GrenadeLauncher grenade, GrenadeLauncher m203, Flamethrower flame,
                        HitscanGun m9, HitscanGun m1911, HitscanGun skorpion) {
        this.grenade = grenade;
        this.m203 = m203;
        this.flame = flame;
        this.m9 = m9;
        this.m1911 = m1911;
        this.skorpion = skorpion;
    }

    public void ammo(Arsenal arsenal, AmmoBox ammoBox) {
        this.arsenal = arsenal;
        this.ammoBox = ammoBox;
    }

    public void buildTool(BuildPieces pieces) {
        this.buildPieces = pieces;
    }

    public void utilities(UtilityService utilities) {
        this.utilities = utilities;
    }

    public void bandages(BandageHandler bandages) {
        this.bandages = bandages;
    }

    public void packAvailable(boolean available) {
        this.packAvailable = available;
    }

    /** A normal-priority action-bar notice; the weapons use it for ammo and fuel feedback. */
    public void notify(Player player, Component message) {
        hud.notice(player, Notices.Priority.NORMAL, message);
    }

    public Match match() { return match; }
    Arena arena() { return arena; }
    Participant participant(Player p) { return players.get(p.getUniqueId()); }

    public void openAdvancements(Player player) { advancements.open(player); }

    /** Populates the native LastStand advancements tab when a player joins. */
    public void syncAdvancements(Player player) { advancements.sync(player); }

    /** Drops per-session LastStand advancement sync state when a player quits. */
    public void forgetAdvancements(UUID playerId) { advancements.forget(playerId); }

    /** Thread-safe: true while this player is a participant. Callable from packet threads. */
    public boolean inMatch(UUID id) { return participantIds.contains(id); }

    /** The spawn point assigned to this player, or the map's primary spawn if none is assigned. */
    Location spawnFor(Player player) {
        Location at = spawns.get(player.getUniqueId());
        return at != null ? at.clone() : arena.playerSpawn();
    }

    /** Spreads the starting players across the map's configured spawn points using its strategy. */
    private void assignSpawns(List<Location> locations) {
        spawns.clear();
        List<Participant> starting = new ArrayList<>(players.values());
        starting.sort(Comparator.comparing(p -> p.player.getName()));
        int[] indices = arena.definition().playerSpawnStrategy().assign(locations.size(), starting.size(), random);
        for (int i = 0; i < starting.size(); i++) {
            spawns.put(starting.get(i).player.getUniqueId(), locations.get(indices[i]));
        }
    }

    // ---- lobby ----

    /** @return null on success, otherwise the reason the player was not added */
    public String join(Player player) {
        UUID id = player.getUniqueId();
        if (players.containsKey(id)) return "You are already in the match";
        if (match.phase() != Match.Phase.LOBBY) {
            return "A match is already running; wait in the lobby for the next one";
        }
        // State left by a crash: give it back before the normal join flow saves it again.
        RecoveryCoordinator.Result recovered = restoreLeftover(player);
        if (recovered != RecoveryCoordinator.Result.OK) {
            if (recovered == RecoveryCoordinator.Result.PENDING) {
                return "Your inventory is still being recovered. Please try again shortly; if this persists, contact an admin.";
            }
            return "Your saved inventory could not be restored. Contact an admin.";
        }
        players.put(id, new Participant(player, store));
        participantIds.add(id);
        return null;
    }

    /** Gives back state left by a crash and sends the player to the lobby.
     * @return OK only when the backup was applied and removed */
    public RecoveryCoordinator.Result restoreLeftover(Player player) {
        // Use the same safe destination guard as stop/leave: an unloaded lobby must not throw
        // inside PlayerJoinEvent. Null makes the coordinator restore to the saved location
        // instead (and still fails safely if that world is gone), retaining the backup (#148).
        return recovery.recover(player, lobbyDestination());
    }

    /** The essentials, once per player. */
    public void welcome(Player player) {
        if (!firstJoinTips) return;
        if (profiles.seen(player.getUniqueId(), "welcomed")) return;
        profiles.markSeen(player.getUniqueId(), "welcomed");
        player.sendMessage(Component.text("Welcome to Last Stand!", NamedTextColor.GOLD));
        player.sendMessage(Component.text("- /laststand join, then /laststand ready to skip the day"));
        player.sendMessage(Component.text("- Press F by day near the core to open the shop"));
        player.sendMessage(Component.text("- Survive the night: build, shoot and revive downed teammates"));
        player.sendMessage(Component.text("- /laststand help lists every topic"));
    }

    public boolean leave(Player player) {
        closeShop(player);
        advancements.saveAndEvict(player.getUniqueId());
        fogVisuals.remove(player.getUniqueId());
        Participant p = players.remove(player.getUniqueId());
        participantIds.remove(player.getUniqueId());
        spawns.remove(player.getUniqueId());
        ready.remove(player.getUniqueId());
        if (p == null) return false;
        try {
            hud.leave(player);
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "HUD teardown failed for " + player.getUniqueId(), e);
        }
        arsenal.cancel(player.getUniqueId());
        ammoBox.cancel(player.getUniqueId());
        if (match.phase() != Match.Phase.LOBBY) {
            restoreAfterMatch(p, lobbyDestination());
        }
        // The only unready player left: skip the day instead of waiting out the clock.
        if (match.phase() == Match.Phase.DAY && standingCount() > 0 && readyCount() >= standingCount()) {
            announce("Everyone is ready", "Skipping to night");
            match.skipDay();
        }
        hud.update(state());
        return true;
    }

    /**
     * Resolves the lobby destination once for a bulk restore. A missing/unloaded lobby world must
     * not abort every player's restore: return null so each player is restored in place (inventory,
     * mode and attributes still go back; the backup is retained if the teleport cannot succeed).
     */
    private Location lobbyDestination() {
        try {
            return lobby.spawn();
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING,
                    "Lobby spawn unavailable (" + e.getMessage() + "); restoring players in place", e);
            return null;
        }
    }

    /**
     * Restores one participant after a match. Every step is isolated so a single failure (bad
     * player state, teleport/world problem) cannot skip restoration for the players after them or
     * abort the caller's remaining shutdown (#148). The durable backup is retained on failure and
     * the join-time RecoveryCoordinator retries it.
     */
    private void restoreAfterMatch(Participant p, Location destination) {
        try {
            boolean restored = p.restoreTo(destination);
            // Restore lobby attributes/health even if backup removal failed; the backup is kept
            // and retried on the next join.
            p.normal();
            p.heal();
            p.restoreAttributes();
            if (!restored) {
                plugin.getLogger().warning("Could not fully restore inventory for " + p.player.getUniqueId()
                        + "; the backup was kept and will be retried on the next join.");
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Failed to restore player " + p.player.getUniqueId()
                            + "; their backup is retained for join-time recovery", e);
        }
    }

    /** Restores every participant at match stop, one isolated failure never aborts the loop. */
    private void restoreAllPlayers() {
        if (match.phase() == Match.Phase.LOBBY) return;
        Location destination = lobbyDestination();
        for (Participant p : new ArrayList<>(players.values())) {
            // Stop() does not go through leave(), so HUD/scoreboard/tab teardown happens here.
            try {
                hud.leave(p.player);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "HUD teardown failed for " + p.player.getUniqueId(), e);
            }
            restoreAfterMatch(p, destination);
        }
    }

    /** Toggles ready-to-skip for the current day. */
    public String ready(Player player) {
        if (match.phase() != Match.Phase.DAY) return "Not during the day";
        Participant p = players.get(player.getUniqueId());
        if (p == null) return "Join first";
        if (p.state != Participant.State.STANDING) return "Only standing players can ready";
        if (!ready.add(player.getUniqueId())) ready.remove(player.getUniqueId());
        int total = standingCount(), count = readyCount();
        hud.notice(player, Notices.Priority.NORMAL, Component.text("Ready " + count + "/" + total));
        if (total > 0 && count >= total) {
            announce("Everyone is ready", "Skipping to night");
            match.skipDay();
        }
        hud.update(state());
        return "Ready " + count + "/" + total;
    }

    /**
     * A dry start is the zero-player console simulation (headless wave run). It must never run the
     * destructive backup/clear/teleport/kit sequence for real joined players (#147).
     */
    static boolean dryStartAllowed(boolean dry, int joinedPlayers) {
        return !dry || joinedPlayers == 0;
    }

    /** @param dry run the zero-player console simulation; rejected while players are joined */
    public String start(boolean dry) {
        if (match.phase() != Match.Phase.LOBBY) return "A match is already running";
        if (players.isEmpty() && !dry) return "Nobody has joined";
        if (!dryStartAllowed(dry, players.size())) {
            return "Dry start is a zero-player console test; have players leave, or run /laststand match start without 'dry'";
        }
        if (arena.world().getDifficulty() == Difficulty.PEACEFUL) return "Difficulty is peaceful";
        if (!hasRequiredStartingWeapon(m9 != null, m9 != null && m9.enabled())) {
            return "M9 must be enabled (weapons.m9.enabled) for the M9-only starting loadout";
        }
        List<Location> spawnLocations;
        try {
            spawnLocations = arena.playerSpawns();
        } catch (IllegalStateException e) {
            return "Player spawn is invalid: " + e.getMessage();
        }
        // Persist every pre-match inventory in one atomic write before clearing any of them.
        // If any backup fails, the whole batch is rolled back and no player is left with an
        // orphaned recovery record.
        List<Participant> starting = new ArrayList<>(players.values());
        for (Participant p : starting) {
            UUID id = p.player.getUniqueId();
            if (store.player(id) != null && store.pendingBootId(id) != null) {
                return "Recovery is pending for " + p.player.getName() + "; resolve it before starting";
            }
        }
        // Snapshot pre-perk attribute baselines first so the durable backup can restore them after
        // a crash (Reinforced writes the MAX_HEALTH base; Quickstep writes walk speed).
        starting.forEach(Participant::captureBaselines);
        List<StateStore.PlayerSave> saves = new ArrayList<>(starting.size());
        for (Participant p : starting) saves.add(p.capture());
        if (!store.savePlayers(saves)) return "Could not save every player's inventory; the match was not started";
        for (int i = 0; i < starting.size(); i++) starting.get(i).installSaved(saves.get(i));
        for (Participant p : starting) p.clearInventory();
        dryRun = dry;
        fogVisuals.clearAll();
        zombies.clear();
        arena.removePlaced();
        if (utilities != null) utilities.clear();
        // Map-defined base health (map.yml base:) overrides the configured default for this match.
        var base = arena.definition().base();
        if (base.hasHealthOverride()) match.setShopMax(base.health());
        match.start();
        ready.clear();
        sessionKills.clear();
        sessionRevives.clear();
        arsenal.clear();
        ammoBox.reset();
        upgradeLevels.clear();
        // Snapshot each player's perk loadout from their persistent profile.
        players.values().forEach(p -> {
            PerkProfile saved = profiles.loadPerks(p.player.getUniqueId());
            p.setPerkLoadout(saved);
        });
        assignSpawns(spawnLocations);
        players.values().forEach(this::enter);
        wallet.clear();
        modifier = Modifier.NONE;
        players.values().forEach(p -> p.give(kit()));
        envTimeOffset = arena.definition().environment().timeOffset();
        worldTime(SkyTime.DAY);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20, 20);
        announce("Night 1 is coming", "Build your defenses");
        hud.update(state());
        return "Match started";
    }

    private void enter(Participant p) {
        p.stand(spawnFor(p.player), p.maxHealth());
        hud.enter(p.player);
    }

    public void stop() {
        try {
            teardownMatchRuntime();
        } catch (RuntimeException e) {
            // Never let a teardown failure skip player restoration and match reset below.
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Match runtime teardown failed", e);
        } finally {
            try {
                players.values().forEach(p -> closeShop(p.player));
                if (!advancements.saveAll()) {
                    plugin.getLogger().warning("Could not save advancement progress on match stop");
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Advancement save on stop failed", e);
            }
            modifier = Modifier.NONE;
            // Per-player isolation lives inside; this must run even if teardown threw (#148).
            restoreAllPlayers();
            players.clear();
            participantIds.clear();
            spawns.clear();
            try {
                arena.removePlaced();
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not remove placed blocks on stop", e);
            }
            match.reset();
            director = null; // a stopped match must never leave a director to process a later night
            endingIn = 0;
            if (ammoBox != null) {
                try {
                    ammoBox.reset();
                } catch (RuntimeException e) {
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "Ammo box reset on stop failed", e);
                }
            }
        }
    }

    /** Cancels tasks and clears every per-match entity/weapon/utility runtime. */
    private void teardownMatchRuntime() {
        if (bandages != null) bandages.clearAll();
        if (task != null) task.cancel();
        task = null;
        cancelFades();
        fogVisuals.clearAll();
        zombies.clear();
        zombies.sunburn(false);
        if (utilities != null) utilities.clear();
        if (grenade != null) grenade.clear();
        if (m203 != null) m203.clear();
        if (flame != null) flame.clear();
        if (m9 != null) m9.clear();
        if (m1911 != null) m1911.clear();
        if (skorpion != null) skorpion.clear();
        if (arsenal != null) arsenal.clear();
        sessionKills.clear();
        sessionRevives.clear();
        ready.clear();
    }

    // ---- loop ----

    private void second() {
        if (endingIn > 0) {
            if (--endingIn == 0) stop();
            return;
        }
        tickDowned();
        players.values().forEach(p -> sweepOffhand(p.player));
        applyFog();
        // Check base destruction FIRST (priority over victory)
        Match.Event baseCheck = match.second();
        if (baseCheck == Match.Event.LOST) {
            end();
            return;
        }

        if (match.phase() == Match.Phase.NIGHT) {
            // Process Wave Director (only if the core objective is still alive)
            if (director != null && !director.nightComplete() && match.coreObjectiveHealth().isAlive()) {
                if (assaultBreakLeft > 0) {
                    assaultBreakLeft--;
                    if (assaultBreakLeft == 0 && zombies.alive().isEmpty() && director.currentAssault() < director.groupCount()) {
                        director.advance();
                        currentAssault = director.currentAssault();
                    }
                } else if (director.groupComplete() && director.currentAssault() < director.groupCount()) {
                    // group complete, start inter-assault break
                    if (interAssaultBreakSeconds <= 0) {
                        // zero delay: advance immediately
                        if (zombies.alive().isEmpty()) {
                            director.advance();
                            currentAssault = director.currentAssault();
                        }
                    } else {
                        // start countdown
                        assaultBreakLeft = interAssaultBreakSeconds;
                    }
                }

                if (assaultBreakLeft == 0 && !director.nightComplete() && director.hasPending()) {
                    int alive = zombies.alive().size();
                    while (director.hasPending() && alive < maxAlive) {
                        WaveDirector.SpawnType type = director.peekNext();
                        if (type == null) break;
                        ZombieType zt;
                        if (type == WaveDirector.SpawnType.WALKER && !specialWalkerQueue.isEmpty()) {
                            zt = specialWalkerQueue.poll();
                        } else {
                            zt = toZombieType(type);
                        }
                        double hm = director.currentHealthMultiplier();
                        boolean boss = (type == WaveDirector.SpawnType.BOSS);
                        boolean ok = boss
                                ? zombies.spawn(zt, hm * (0.5 + 0.25 * Math.max(1, standingCount())), true, standingCount())
                                : zombies.spawn(zt, hm, true, standingCount());
                        if (ok) {
                            director.confirmSpawn();
                            alive++;
                        } else {
                            director.skipPending();
                        }
                    }
                }

                if (assaultBreakLeft == 0) {
                    cullStragglers();
                }

                if (director.groupComplete() && assaultBreakLeft == 0 && match.coreObjectiveHealth().isAlive()) {
                    if (director.currentAssault() < director.groupCount()) {
                        if (interAssaultBreakSeconds <= 0) {
                            if (zombies.alive().isEmpty()) {
                                director.advance();
                                currentAssault = director.currentAssault();
                            }
                        } else {
                            assaultBreakLeft = interAssaultBreakSeconds;
                        }
                    } else {
                        Match.Event evt = match.endNight();
                        if (evt == Match.Event.WON) {
                            advancements.recordAll(players.values().stream()
                                    .filter(p -> p.state != Participant.State.OUT).map(p -> p.player).toList(),
                                    Criterion.NIGHTS_SURVIVED, 1);
                            advancements.recordAll(players.values().stream()
                                    .filter(p -> p.state == Participant.State.STANDING).map(p -> p.player).toList(),
                                    Criterion.WINS, 1);
                            end();
                        } else if (evt == Match.Event.DAY_STARTED) {
                            startDay();
                        }
                    }
                }
            }
        }
        int standing = dryRun ? 1
                : (int) players.values().stream().filter(p -> p.state == Participant.State.STANDING).count();

        switch (baseCheck) {
            case NIGHT_STARTED -> startNight();
            case DAY_STARTED -> {} // handled above
            case WON -> {} // handled above
            case LOST -> end();
            case NONE -> {}
        }
        nameBosses();
        hud.update(state());
    }

    /** The per-second drip: a pure count from the curve, capped by max-alive, drawn from the night's mix. */
    private ZombieType toZombieType(WaveDirector.SpawnType type) {
        return switch (type) {
            case WALKER -> ZombieType.WALKER;
            case CLIMBER -> ZombieType.CLIMBER;
            case RUNNER -> ZombieType.RUNNER;
            case BOMBER -> ZombieType.BOMBER;
            case BOSS -> ZombieType.BOSS;
        };
    }

    /** Glow then remove zombies that stopped making progress; a boss is relocated instead. */
    private void cullStragglers() {
        // Snapshot: forget() removes entries from the same live map alive() returns.
        for (Zombie z : List.copyOf(zombies.alive())) {
            long idle = zombies.idleTicks(z);
            if (idle >= removeSeconds * 20L) {
                if (zombies.type(z) == ZombieType.BOSS) zombies.relocate(z);
                else { zombies.forget(z); z.remove(); }
            } else {
                z.setGlowing(idle >= glowSeconds * 20L); // clears again once it makes progress
            }
        }
    }

    private void startNight() {
        if (dawnClearTask != null) { // a very short day: clear the leftovers before the next night
            dawnClearTask.cancel();
            dawnClearTask = null;
            zombies.clear();
            zombies.sunburn(false);
        }
        zombies.context(match.night(), modifier.name());
        director = WaveDirector.forNight(match.night(), players.size(), modifier);
        totalAssaults = director.groupCount();
        currentAssault = 1;
        assaultBreakLeft = 0;
        healthMultiplier = director.currentHealthMultiplier();
        // Special zombies: replace walker slots
        specialWalkerQueue.clear();
        int totalWalkers = 0;
        for (var grp : AssaultPlan.groups(match.night(), players.size(), modifier)) {
            totalWalkers += grp.walkers();
        }
        specialWalkerQueue.addAll(SpecialMix.apply(match.night(), totalWalkers, disabledTypes(), random));
        players.values().forEach(p -> closeShop(p.player));
        ready.clear();
        fadeTime(SkyTime.DAY, SkyTime.DUSK_END, 4 * 20, () -> worldTime(SkyTime.NIGHT));
        announce("Night " + match.night(), "Assault 1/" + totalAssaults + " — " + AssaultPlan.totalZombies(match.night(), players.size(), modifier) + " zombies"
                + (modifier == Modifier.NONE ? "" : " (" + modifier.title + ")"));
        applyFog();
    }

    private void startDay() {
        // The night's director is finished. Null it so a stale director can never process
        // the next night's first tick (second() runs the director block before the
        // NIGHT_STARTED event creates the replacement) — that double-advanced nights.
        director = null;
        fogVisuals.clearAll();
        if (utilities != null) utilities.clear();
        zombies.sunburn(true);
        // Zombies are spawned with daylight burning disabled; enable it now so the horde
        // burns visibly instead of being removed before it can burn.
        zombies.setBurnInDay(true);
        fadeTime(SkyTime.NIGHT, SkyTime.SUNRISE_END, 6 * 20, () -> worldTime(SkyTime.DAY));
        // Burning removes the horde; this is only a backstop for zombies that could not burn
        // (e.g. stuck underground), well after they should be gone.
        dawnClearTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            zombies.clear();
            zombies.sunburn(false);
            dawnClearTask = null;
        }, 40 * 20L);
        ready.clear();
        advancements.recordAll(players.values().stream()
                .filter(p -> p.state != Participant.State.OUT).map(p -> p.player).toList(),
                Criterion.NIGHTS_SURVIVED, 1);
        if (!advancements.saveAll()) {
            plugin.getLogger().warning("Could not save advancement progress at dawn");
        }
        for (Participant p : players.values()) {
            if (p.state != Participant.State.STANDING) p.stand(spawnFor(p.player), p.maxHealth());
            p.heal();
            int bonus = PerkRules.nightReward(nightBonus, p.perk("econ_payday"));
            wallet.add(p.player.getUniqueId(), bonus);
            p.player.sendMessage(Component.text("+$" + bonus + " for surviving. You have $"
                    + wallet.balance(p.player.getUniqueId())));
        }
        var cfg = plugin.getConfig();
        modifier = cfg.getBoolean("modifiers.enabled", true)
                ? Modifier.roll(match.night(), cfg.getInt("modifiers.from-night", 3), modifier, new Random())
                : Modifier.NONE;
        announce("Sunrise", "Night " + match.night() + " is over");
        warn();
        if (dawnTips) {
            Component tip = Component.text("Tip: " + Tips.hint(match.night()), NamedTextColor.GRAY);
            players.values().forEach(p -> p.player.sendMessage(tip));
        }
        for (ZombieType debut : SpecialMix.debuts(match.night(), disabledTypes())) {
            Component notice = Component.text("New tonight: " + debut.label());
            players.values().forEach(p -> p.player.sendMessage(notice));
        }
    }

    private int envTimeOffset;

    /** Sets the world clock, shifted by the active map's environment time offset. */
    private void worldTime(int ticks) {
        arena.world().setTime(SkyTime.offset(ticks, envTimeOffset));
    }

    /** Fades the world clock from one time to another, then runs the completion step. */
    private void fadeTime(int from, int to, int ticks, Runnable done) {
        cancelFades();
        int[] elapsed = {0};
        skyTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            elapsed[0]++;
            worldTime(SkyTime.at(elapsed[0], ticks, from, to));
            if (elapsed[0] >= ticks) {
                skyTask.cancel();
                skyTask = null;
                done.run();
            }
        }, 1, 1);
    }

    private void cancelFades() {
        if (skyTask != null) {
            skyTask.cancel();
            skyTask = null;
        }
        if (dawnClearTask != null) {
            dawnClearTask.cancel();
            dawnClearTask = null;
        }
    }

    private Set<ZombieType> disabledTypes() {
        Set<ZombieType> disabled = EnumSet.noneOf(ZombieType.class);
        for (String name : plugin.getConfig().getStringList("zombies.disabled")) {
            try {
                disabled.add(ZombieType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("config: unknown zombie type " + name);
            }
        }
        return disabled;
    }

    /** Enters RESULTS, shows the summary, and returns everyone to the lobby after results-seconds. */
    private void end() {
        fogVisuals.clearAll();
        zombies.clear();
        if (utilities != null) utilities.clear();
        // mix removed
        boolean victory = match.outcome() == Match.Outcome.VICTORY;
        String title = victory ? "You survived" : "Game over";
        String subtitle = victory ? "All nights cleared" : "The base was destroyed";
        announce(title, subtitle);
        grantProgression(victory);

        int totalKills = sessionKills.values().stream().mapToInt(Integer::intValue).sum();
        int totalRevives = sessionRevives.values().stream().mapToInt(Integer::intValue).sum();
        List<ResultsLines.PlayerStat> stats = players.values().stream()
                .map(p -> new ResultsLines.PlayerStat(p.player.getName(),
                        sessionKills.getOrDefault(p.player.getUniqueId(), 0),
                        sessionRevives.getOrDefault(p.player.getUniqueId(), 0)))
                .toList();
        List<String> lines = ResultsLines.lines(new ResultsLines.Summary(victory, match.night(), match.nights(),
                match.shop(), match.shopMax(), totalKills, totalRevives, stats));
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            NamedTextColor color = i == 0 ? (victory ? NamedTextColor.GOLD : NamedTextColor.RED) : NamedTextColor.GRAY;
            Component message = Component.text(line, color);
            players.values().forEach(p -> p.player.sendMessage(message));
            plugin.getLogger().info(line);
        }
        endingIn = resultsSeconds;
    }

    // ---- night modifiers ----

    private void warn() {
        if (modifier == Modifier.NONE) return;
        Component message = Component.text("Tonight: " + modifier.title + ". " + modifier.warning);
        players.values().forEach(p -> p.player.sendMessage(message));
    }

    /** For testing: choose the coming night's modifier by day. */
    public String forceModifier(Modifier forced) {
        if (match.phase() != Match.Phase.DAY) return "Only during the day";
        if (!plugin.getConfig().getBoolean("modifiers.enabled", true)) return "Modifiers are disabled";
        modifier = forced;
        warn();
        return "Tonight: " + forced.name();
    }

    /** Debug/test hook: rolls tonight's modifier using the live config and current night. */
    public String debugRollModifier() {
        if (match.phase() != Match.Phase.DAY) return "Only during the day";
        if (!plugin.getConfig().getBoolean("modifiers.enabled", true)) return "Modifiers are disabled";
        var cfg = plugin.getConfig();
        modifier = Modifier.roll(match.night(), cfg.getInt("modifiers.from-night", 3), modifier, random);
        warn();
        return "Tonight: " + modifier.name();
    }

    /** Debug/test hook: gives a weapon with an optional clamped ammo setting for both pools. */
    public String debugGiveItem(Player player, String weaponId, Integer ammo) {
        Gun gun = switch (weaponId) {
            case "m9" -> m9;
            case "m1911" -> m1911;
            case "skorpion" -> skorpion;
            case "grenade_launcher" -> grenade;
            case "m203" -> m203;
            case "flamethrower" -> flame;
            default -> null;
        };
        if (gun == null) return "Unknown weapon: " + weaponId;
        if (!gun.enabled()) return gun.label() + " is disabled";
        ItemStack item = gun.item();
        if (ammo != null) {
            int value = Math.max(0, ammo);
            int magazine = Math.min(value, gun.spec().magazine());
            int reserve = Math.min(value, gun.spec().reserve());
            arsenal.write(gun, item, new Rounds(magazine, reserve));
        }
        var leftover = player.getInventory().addItem(item);
        leftover.values().forEach(stack -> player.getWorld().dropItem(player.getLocation(), stack));
        Rounds rounds = arsenal.rounds(item);
        return "Gave " + gun.label() + " (" + rounds.magazine() + " | " + rounds.reserve() + ")";
    }

    /**
     * Debug/test hook: forces a specific night, or with null toggles the current phase
     * (DAY starts that night immediately; NIGHT ends and resolves it like a normal sunrise).
     */
    public String debugNight(Integer requested) {
        if (!match.running()) return "No running match";
        if (requested == null) {
            if (match.phase() == Match.Phase.DAY) {
                match.forceNight(match.night());
                startNight();
                hud.update(state());
                return "Night " + match.night() + " started";
            }
            Match.Event evt = match.endNight();
            if (evt == Match.Event.WON) {
                advancements.recordAll(players.values().stream()
                        .filter(p -> p.state != Participant.State.OUT).map(p -> p.player).toList(),
                        Criterion.NIGHTS_SURVIVED, 1);
                advancements.recordAll(players.values().stream()
                        .filter(p -> p.state == Participant.State.STANDING).map(p -> p.player).toList(),
                        Criterion.WINS, 1);
                end();
                return "Match won";
            }
            if (evt == Match.Event.DAY_STARTED) {
                startDay();
                hud.update(state());
                return "Day " + match.night() + " started";
            }
            return "Nothing to change";
        }
        if (requested < 1 || requested > match.nights()) {
            return "Night must be between 1 and " + match.nights();
        }
        if (match.phase() == Match.Phase.NIGHT) {
            zombies.clear();
            zombies.sunburn(false);
        }
        if (!match.forceNight(requested)) return "No running match";
        startNight();
        hud.update(state());
        return "Night " + requested + " started";
    }

    /**
     * Debug/test hook: simulates a shop purchase without a player present. Shared items apply
     * their effect; personal items are validated and priced but no inventory is changed.
     */
    public String debugShop(String itemId) {
        var opt = ShopCatalogue.byId(itemId);
        if (opt.isEmpty()) return "Unknown shop item: " + itemId;
        ShopItemDef def = opt.get();
        if (match.phase() != Match.Phase.DAY) return "The shop is only open by day";
        if (!isShopItemAvailable(def)) return def.displayName() + " is unavailable";
        int price = Math.max(0, shopPrice(def.id(), def.defaultPrice()));
        if (def.ownership() == Ownership.PERSONAL) {
            createShopItem(def);
            return "Simulated purchase: " + def.displayName() + " ($" + price + ") ok (personal; no inventory changed)";
        }
        switch (def.id()) {
            case "repair" -> {
                if (match.shop() >= match.shopMax()) return "Shop already at full health";
                repairShop(100);
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") applied";
            }
            case "base_reinforce" -> {
                if (upgradeLevel("base_reinforce") >= 1) return "Already reinforced";
                setUpgradeLevel("base_reinforce", 1);
                applyBaseReinforceUpgrade(1);
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") applied";
            }
            case "ammo" -> {
                if (ammoBox == null) return "Ammo box is unavailable";
                if (ammoBox.supply().used() == 0) return "The ammo box is already full";
                var cfg = plugin.getConfig();
                int lot = Math.max(cfg.getInt("ammo.box.min-lot", 500), ammoBox.supply().capacity() / 4);
                int restocked = ammoBox.restock(Math.min(ammoBox.supply().used(), lot));
                return "Simulated purchase: restocked " + restocked + " ammo units";
            }
            default -> {
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") ok";
            }
        }
    }

    /** Debug/test hook: stops the match and clears zombies, placed blocks and utilities. */
    public String debugReset() {
        stop();
        zombies.clear();
        arena.removePlaced();
        return "Debug reset complete";
    }

    /** Synchronizes the per-player post-effect with the current desired fog state. */
    private void applyFog() {
        boolean night = match.phase() == Match.Phase.NIGHT;
        for (Participant p : players.values()) {
            boolean desired = FogRule.desired(modifier == Modifier.FOG, night,
                    p.state == Participant.State.OUT);
            fogVisuals.sync(p.player.getUniqueId(), desired);
        }
    }

    /** Package-private testable prerequisite for the M9-only starting loadout. */
    static boolean hasRequiredStartingWeapon(boolean m9Present, boolean m9Enabled) {
        return m9Present && m9Enabled;
    }

    /** Starting gear: M9 only. Everything else is bought in the shop. */
    private List<ItemStack> kit() {
        List<ItemStack> kit = new ArrayList<>();
        kit.add(m9.item());
        return kit;
    }

    // ---- shop ----

    boolean inShopRange(Player player) {
        Participant p = participant(player);
        if (p == null) return false;
        return player.getWorld().equals(arena.world())
                && player.getLocation().distanceSquared(arena.core()) <= shopRange * shopRange;
    }

    private int ammoPrice() {
        return Math.max(0, plugin.getConfig().getInt("ammo.box.price-per-unit", 1));
    }

    private double perkBonus(Player player, String perkId) {
        Participant p = participant(player);
        return p == null ? 0 : p.perk(perkId);
    }

    public ToDoubleFunction<Player> bonusOf(String perkId) {
        return player -> perkBonus(player, perkId);
    }

    private void grantProgression(boolean victory) {
        int nightsSurvived = victory ? match.nights() : Math.max(0, match.night() - 1);
        for (Participant p : players.values()) {
            UUID id = p.player.getUniqueId();
            int kills = Math.min(sessionKills.getOrDefault(id, 0), xpKillCap);
            int revives = sessionRevives.getOrDefault(id, 0);
            long earned = PerkProgression.matchXp(xpRates, victory, nightsSurvived, kills, revives);
            PerkProfile profile = profiles.loadPerks(id);
            int before = profile.playerLevel();
            profile.addXp(earned);
            if (!profiles.savePerks(id, profile)) {
                p.player.sendMessage(Component.text("Could not save your perk XP", NamedTextColor.RED));
                continue;
            }
            int gained = profile.playerLevel() - before;
            String levelUp = gained > 0
                    ? " - level " + profile.playerLevel() + "! (+" + gained + " perk point(s))" : "";
            p.player.sendMessage(Component.text("+" + earned + " perk XP" + levelUp, NamedTextColor.AQUA));
        }
    }

    private int ammoCost(UUID id, int units) {
        Participant p = players.get(id);
        double discount = p == null ? 0 : p.perk("econ_quartermaster");
        return PerkRules.ammoRestockCost((long) units * ammoPrice(), discount);
    }

    private int purchasableAmmoUnits(UUID id, int cash) {
        int minLot = plugin.getConfig().getInt("ammo.box.min-lot", 500);
        int units = Math.min(ammoBox.supply().used(), Math.max(minLot, ammoBox.supply().capacity() / 4));
        while (units > 0 && ammoCost(id, units) > cash) units--;
        return units;
    }

    /** @return why this player cannot shop now, or null */
    boolean isShopEligible(Player player) { return shopRefusal(player) == null; }

    Wallet wallet() { return wallet; }

    public ProfileStore profiles() { return profiles; }

    int shopPrice(String id, int defaultPrice) {
        return plugin.getConfig().getInt("shop.prices." + id, defaultPrice);
    }

    /** Returns true when the requested shop item can actually be delivered. */
    boolean isShopItemAvailable(ShopItemDef def) {
        var utility = UtilityType.byId(def.id());
        if (utility.isPresent()) return utilities == null || utilities.enabled(utility.get());
        return isShopItemAvailableById(def.id(),
                m1911 != null && m1911.enabled(),
                skorpion != null && skorpion.enabled(),
                grenade != null && grenade.enabled(),
                m203 != null && m203.enabled(),
                flame != null && flame.enabled(),
                buildPieces != null && buildPieces.enabled());
    }

    /** Package-private testable mapping from item ID to weapon/tool enabled state. */
    static boolean isShopItemAvailableById(String id, boolean m1911Enabled, boolean skorpionEnabled,
                                           boolean grenadeEnabled, boolean m203Enabled,
                                           boolean flameEnabled, boolean buildPiecesEnabled) {
        return switch (id) {
            case "m1911" -> m1911Enabled;
            case "skorpion" -> skorpionEnabled;
            case "grenade_launcher" -> grenadeEnabled;
            case "m203" -> m203Enabled;
            case "flamethrower" -> flameEnabled;
            case "build_tool" -> buildPiecesEnabled;
            default -> true;
        };
    }

    ItemStack createShopItem(ShopItemDef def) {
        var utility = UtilityType.byId(def.id());
        if (utility.isPresent() && utilities != null) {
            return utilities.item(utility.get(), def.icon(), def.description(),
                    shopPrice(def.id(), def.defaultPrice()));
        }
        if (def.id().equals("m1911") && m1911 != null && m1911.enabled()) return m1911.item().clone();
        if (def.id().equals("skorpion") && skorpion != null && skorpion.enabled()) return skorpion.item().clone();
        if (def.id().equals("grenade_launcher") && grenade != null && grenade.enabled()) return grenade.item().clone();
        if (def.id().equals("m203") && m203 != null && m203.enabled()) return m203.item().clone();
        if (def.id().equals("flamethrower") && flame != null && flame.enabled()) return flame.item().clone();
        if (def.id().equals("build_tool") && buildPieces != null && buildPieces.enabled()) return buildPieces.tool().clone();
        ItemStack stack = new ItemStack(def.icon(), def.amount());
        if (BandageRules.ITEM_ID.equals(def.id())) {
            if (packAvailable) stack.setData(DataComponentTypes.ITEM_MODEL, BandageHandler.ITEM_MODEL);
            stack.editMeta(meta -> {
                meta.displayName(Component.text("Bandage", NamedTextColor.WHITE));
                meta.lore(List.of(
                        Component.text("Right-click to heal 10% max HP (1.5s)", NamedTextColor.GRAY),
                        Component.text("Right-click a teammate to heal them", NamedTextColor.DARK_GRAY)));
            });
        }
        if (stack.getItemMeta() != null) {
            var meta = stack.getItemMeta();
            meta.getPersistentDataContainer().set(
                new org.bukkit.NamespacedKey("laststand", "purchased"),
                org.bukkit.persistence.PersistentDataType.STRING, def.id());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    boolean giveItem(Player player, ItemStack item) {
        var leftovers = player.getInventory().addItem(item);
        return leftovers.isEmpty();
    }

    /**
     * Variable-priced ammo restock. Ammo is priced solely through {@code ammo.box.price-per-unit}
     * (plus the Quartermaster discount); the generic fixed {@code shop.prices.ammo} fee is not
     * charged for this service.
     *
     * @return true only when units were actually restocked and charged; false on full box,
     *         insufficient funds, or a zero restock (the caller reports failure, not success).
     */
    boolean restockAmmo(Player player) {
        UUID id = player.getUniqueId();
        if (ammoBox.supply().used() == 0) {
            hud.notice(player, Notices.Priority.HIGH, Component.text("The ammo box is already full"));
            return false;
        }
        int units = purchasableAmmoUnits(id, wallet.balance(id));
        if (units == 0) {
            hud.notice(player, Notices.Priority.HIGH, Component.text("Not enough money"));
            return false;
        }

        int cost = ammoCost(id, units);
        wallet.spend(id, cost);
        if (ammoBox.restock(units) == 0) {
            wallet.add(id, cost);
            hud.notice(player, Notices.Priority.HIGH, Component.text("The ammo box is already full"));
            return false;
        }
        return true;
    }

    int upgradePrice(String trackId, int level) {
        return ShopPricing.upgradePrice(plugin.getConfig(), trackId, level);
    }

    boolean repairShop(int amount) { return match.repairShop(amount); }

    int upgradeLevel(String trackId) {
        return upgradeLevels.getOrDefault(trackId, 0);
    }

    void setUpgradeLevel(String trackId, int level) {
        upgradeLevels.put(trackId, level);
    }

    void applyBaseReinforceUpgrade(int level) {
        int newMax = match.shopMax() + 50;
        match.setShopMax(newMax);
        match.repairShop(newMax); // heal to new max
    }

    private final java.util.Map<String, Integer> upgradeLevels = new java.util.HashMap<>();

    /** @return why this player cannot shop now, or null */
    private String shopRefusal(Player player) {
        Participant p = participant(player);
        if (p == null || p.state != Participant.State.STANDING) return "You can't shop right now";
        if (match.phase() != Match.Phase.DAY) return "The shop is only open by day";
        if (!player.getWorld().equals(arena.world())
                || player.getLocation().distanceSquared(arena.core()) > shopRange * shopRange) {
            return "Get closer to the shop";
        }
        return null;
    }

    public void notice(Player player, String message) {
        hud.notice(player, Notices.Priority.HIGH, Component.text(message));
    }

    void openShop(Player player) {
        String refusal = shopRefusal(player);
        if (refusal != null) hud.notice(player, Notices.Priority.HIGH, Component.text(refusal));
        else player.openInventory(new ShopMenu(wallet.balance(player.getUniqueId()), ShopScreen.CATEGORIES,
                null, null, ShopCatalogue.all(), this::shopPrice, packAvailable).getInventory());
    }

    /** Open a specific shop screen for a player who has already passed eligibility. */
    void openShop(Player player, ShopScreen screen, ShopCategory category, ShopItemDef item,
                  List<ShopItemDef> items) {
        player.openInventory(new ShopMenu(wallet.balance(player.getUniqueId()), screen, category, item,
                items, this::shopPrice, packAvailable).getInventory());
    }

    /** Open the perk selection menu for a lobby player. */
    public void openPerkMenu(Player player, PerkProfile profile) {
        player.openInventory(new PerkMenu(profile).getInventory());
    }

    /** Save a perk profile to the player's persistent profile. @return true when persisted */
    boolean savePerkProfile(Player player, PerkProfile profile) {
        return profiles.savePerks(player.getUniqueId(), profile);
    }

    private void closeShop(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopMenu) player.closeInventory();
    }

    private void tickDowned() {
        List<Participant> downed = new ArrayList<>();
        for (Participant p : players.values()) {
            if (p.state != Participant.State.DOWNED) continue;
            downed.add(p);
            Participant helper = players.values().stream()
                    .filter(o -> o.state == Participant.State.STANDING && o.player.isSneaking()
                            && o.player.getWorld().equals(p.player.getWorld())
                            && o.player.getLocation().distanceSquared(p.player.getLocation()) <= 4)
                    .findFirst().orElse(null);
            int wasProgress = p.reviveProgress;
            int needed = helper == null ? reviveSeconds
                    : PerkRules.reviveSeconds(reviveSeconds, helper.perk("def_medic"));
            ReviveRule.Outcome outcome = ReviveRule.second(helper != null, wasProgress, needed, p.bleedLeft,
                    match.phase() == Match.Phase.NIGHT);
            p.reviveProgress = outcome.progress();
            p.bleedLeft = outcome.bleedLeft();
            bleedRing(p);
            if (helper != null) {
                Component msg = Component.text("Reviving " + p.reviveProgress + "/" + needed);
                hud.notice(helper.player, Notices.Priority.HIGH, msg);
                hud.notice(p.player, Notices.Priority.HIGH, msg);
                reviveLine(helper.player, p.player);
                p.player.getWorld().playSound(p.player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f,
                        1f + 0.1f * p.reviveProgress);
                if (outcome.revived()) {
                    if (p.perk("def_adrenaline") > 0) p.grantAdrenaline();
                    p.stand(p.player.getLocation(), 8);
                    revived(p, helper);
                }
            } else {
                if (wasProgress > 0) interrupted(p);
                hud.notice(p.player, Notices.Priority.HIGH, Component.text("Down! " + p.bleedLeft + "s"));
                if (outcome.out()) bleedOut(p);
            }
        }
        heartbeat(downed);
    }

    /** A shrinking red ring at the feet: the closer to bleed-out, the tighter it gets. */
    private void bleedRing(Participant p) {
        double fraction = bleedSeconds <= 0 ? 0 : Math.clamp(p.bleedLeft / (double) bleedSeconds, 0, 1);
        double radius = 0.4 + 1.2 * fraction;
        Location at = p.player.getLocation();
        World world = at.getWorld();
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2 * i / 10;
            Location point = at.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 1f));
        }
    }

    /** Dots from the helper to the downed player, a heart at the end. */
    private void reviveLine(Player helper, Player downed) {
        Location from = helper.getLocation().add(0, 1, 0);
        Location to = downed.getLocation().add(0, 1, 0);
        World world = to.getWorld();
        for (int i = 1; i <= 4; i++) {
            double t = i / 5.0;
            Location point = from.clone().add((to.getX() - from.getX()) * t,
                    (to.getY() - from.getY()) * t, (to.getZ() - from.getZ()) * t);
            world.spawnParticle(Particle.END_ROD, point, 1, 0.05, 0.05, 0.05, 0);
        }
        world.spawnParticle(Particle.HEART, to, 1, 0.2, 0.2, 0.2, 0);
    }

    private void revived(Participant p, Participant helper) {
        sessionRevives.merge(helper.player.getUniqueId(), 1, Integer::sum);
        advancements.record(helper.player, Criterion.REVIVES, 1);
        Location at = p.player.getLocation().add(0, 1, 0);
        World world = at.getWorld();
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, at, 30, 0.4, 0.5, 0.4, 0.2);
        world.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        world.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
        title(p.player, "Revived", NamedTextColor.GREEN);
        title(helper.player, "Revived", NamedTextColor.GREEN);
    }

    private void interrupted(Participant p) {
        Location at = p.player.getLocation().add(0, 1, 0);
        at.getWorld().spawnParticle(Particle.SMOKE, at, 8, 0.3, 0.3, 0.3, 0.02);
        at.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
    }

    private void bleedOut(Participant p) {
        Location at = p.player.getLocation();
        title(p.player, "OUT", NamedTextColor.RED);
        at.getWorld().playSound(at, Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.6f);
        goOut(p.player);
    }

    /** Moves a participant to OUT and removes their fog immediately. */
    void goOut(Player player) {
        Participant p = participant(player);
        if (p == null) return;
        p.out();
        fogVisuals.remove(player.getUniqueId());
        refreshHud();
    }

    /** One heartbeat per second at most, driven by whoever is closest to bleeding out. */
    private void heartbeat(List<Participant> downed) {
        List<Participant> stillDown = downed.stream().filter(p -> p.state == Participant.State.DOWNED).toList();
        if (stillDown.isEmpty()) {
            heartbeatWait = 0;
            return;
        }
        if (--heartbeatWait > 0) return;
        Participant weakest = stillDown.stream().min(Comparator.comparingInt(p -> p.bleedLeft)).orElseThrow();
        int ticks = ReviveRule.heartbeatTicks(weakest.bleedLeft, bleedSeconds);
        weakest.player.getWorld().playSound(weakest.player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 0.6f,
                ReviveRule.heartbeatPitch(weakest.bleedLeft, bleedSeconds));
        heartbeatWait = Math.max(1, (ticks + 19) / 20);
    }

    private static void title(Player player, String text, NamedTextColor color) {
        player.showTitle(Title.title(Component.text(text, color), Component.empty()));
    }

    void down(Participant p) {
        closeShop(p.player);
        p.down(bleedSeconds);
        players.values().forEach(o -> o.player.sendMessage(Component.text(
                p.player.getName() + " is down. Sneak next to them to revive.")));
        refreshHud();
    }

    /** Pushes the current state to every HUD surface now instead of waiting for the next second. */
    void refreshHud() {
        hud.update(state());
    }

    private HudLines.HudState state() {
        List<HudLines.Downed> downed = new ArrayList<>();
        for (Participant p : players.values()) {
            switch (p.state) {
                case DOWNED -> downed.add(new HudLines.Downed(p.player.getName(), p.bleedLeft));
                case OUT -> downed.add(new HudLines.Downed(p.player.getName(), 0, true));
                default -> {}
            }
        }
        return new HudLines.HudState(match.phase(), match.night(), match.nights(), match.dayLeft(),
                match.nightLeft(), readyCount(), standingCount(),
                modifier == Modifier.NONE ? "" : modifier.title,
                zombies.alive().size(), match.shop(), match.shopMax(),
                currentAssault, totalAssaults, downed);
    }

    /** Boss HP lives on each boss's nameplate, never on the shared bar. */
    private void nameBosses() {
        for (Zombie z : zombies.alive()) {
            if (zombies.type(z) != ZombieType.BOSS) continue;
            z.customName(Component.text("Brute " + (int) Math.ceil(z.getHealth()) + " HP"));
        }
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

    /** Standing participant in a running match - the only player state allowed to fire weapons. */
    public boolean canFire(Player player) {
        Participant p = participant(player);
        return p != null && p.state == Participant.State.STANDING && match.running();
    }

    /** Utilities only act during the defense phase; the service still ticks during the day. */
    public boolean utilityNight() {
        return match.phase() == Match.Phase.NIGHT;
    }

    /** The offhand is a bind surface, not a hand, for participants from match start until they leave or it stops. */
    public boolean offhandLocked(Player player) {
        return match.phase() != Match.Phase.LOBBY && participant(player) != null;
    }

    /** F: refill at the box, reload the held gun, or open the shop. */
    void bind(Player player) {
        if (!match.running()) return;
        BindRules.Decision decision = bindDecision(player);
        switch (decision.action()) {
            case RELOAD -> arsenal.reload(player);
            case REFILL -> ammoBox.refill(player);
            case SHOP -> openShop(player);
            case NONE -> showHint(player, decision);
        }
    }

    /** The held-item event fires before the slot changes, so the caller passes the slot being switched to. */
    void hint(Player player, int slot) {
        if (!match.running()) return;
        showHint(player, bindDecision(player, player.getInventory().getItem(slot)));
    }

    private void showHint(Player player, BindRules.Decision decision) {
        if (decision.hint() != null) hud.notice(player, Notices.Priority.LOW, Component.text(decision.hint()));
    }

    private BindRules.Decision bindDecision(Player player) {
        return bindDecision(player, player.getInventory().getItemInMainHand());
    }

    private BindRules.Decision bindDecision(Player player, ItemStack held) {
        Participant p = participant(player);
        boolean standing = p != null && p.state == Participant.State.STANDING;
        Gun gun = arsenal.gun(held);
        return BindRules.decide(standing, gun == null ? null : gun.spec(), arsenal.rounds(held),
                ammoBox.aimedAt(player), inShopRange(player), match.phase() == Match.Phase.DAY);
    }

    /** The offhand is a bind surface: anything that still reached it goes back to storage, or the floor. */
    private void sweepOffhand(Player player) {
        ItemStack off = player.getInventory().getItemInOffHand();
        if (off == null || off.isEmpty()) return;
        player.getInventory().setItemInOffHand(null);
        player.getInventory().addItem(off).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        // addItem can target the offhand again when storage is full: never bounce it forever.
        ItemStack bounced = player.getInventory().getItemInOffHand();
        if (bounced != null && !bounced.isEmpty()) {
            player.getInventory().setItemInOffHand(null);
            player.getWorld().dropItem(player.getLocation(), bounced);
        }
    }

    @Override
    public boolean canTarget(Player player) {
        if (match.phase() == Match.Phase.LOBBY) return true;
        Participant p = participant(player);
        return p != null && p.state == Participant.State.STANDING;
    }

    @Override
    public void hitShop(int multiplier) { match.damageShop(shopHit * multiplier); }

    @Override
    public void forget(Zombie zombie) { zombies.forget(zombie); }

    @Override
    public void onKill(Player killer, ZombieType type) {
        if (match.running() && participant(killer) != null) {
            sessionKills.merge(killer.getUniqueId(), 1, Integer::sum);
            advancements.record(killer, Criterion.FIRST_KILL, 1);
            advancements.record(killer, Criterion.KILLS, 1);
            if (type == ZombieType.BOSS) advancements.record(killer, Criterion.BOSS_KILLS, 1);
        }
        int configured = plugin.getConfig().getInt("rewards." + type.name().toLowerCase(Locale.ROOT), type.defaultReward());
        int reward = Rewards.forKill(match.running(), participant(killer) != null, configured);
        if (reward <= 0) return;
        Participant kp = participant(killer);
        if (kp != null) reward = PerkRules.killReward(reward, kp.perk("econ_scavenger"));
        wallet.add(killer.getUniqueId(), reward);
        hud.notice(killer, Notices.Priority.NORMAL, Component.text("+$" + reward + " ($" + wallet.balance(killer.getUniqueId()) + ")"));
    }

    @Override
    public void onZombieDeath() {
        if (director != null) director.onDeath();
    }

    static void setAttribute(Player player, Attribute attribute, double value) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }
}
