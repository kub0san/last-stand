package dev.laststand;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.ammo.AmmoBoxListener;
import dev.laststand.arena.Arena;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandDispatcher;
import dev.laststand.command.CommandManager;
import dev.laststand.arena.BuildListener;
import dev.laststand.arena.BuildPieces;
import dev.laststand.game.AdvancementLockout;
import dev.laststand.game.BandageHandler;
import dev.laststand.game.Game;
import dev.laststand.game.FogVisuals;
import dev.laststand.game.GameListener;
import dev.laststand.game.LobbyService;
import dev.laststand.game.PerkListener;
import dev.laststand.game.ShopListener;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapCatalog;
import dev.laststand.map.MapConfigStore;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapValidator;
import dev.laststand.map.MapWorldProvider;
import dev.laststand.map.MapWorldProviders;
import dev.laststand.map.VoidGenerator;
import dev.laststand.map.author.AuthorWandListener;
import dev.laststand.map.author.MapStudio;
import dev.laststand.model.ModelManager;
import dev.laststand.model.bettermodel.BetterModelBootstrap;
import dev.laststand.pack.PackBootstrap;
import dev.laststand.pack.PackManager;
import dev.laststand.packet.PacketManager;
import dev.laststand.packet.listener.AdvancementCleanupListener;
import dev.laststand.packet.outbound.AdvancementPacketSender;
import dev.laststand.setup.SetupService;
import dev.laststand.store.StateStore;
import org.bukkit.inventory.ItemStack;
import dev.laststand.utility.UtilityListener;
import dev.laststand.utility.UtilityService;
import dev.laststand.weapon.Arsenal;
import dev.laststand.weapon.FlameListener;
import dev.laststand.weapon.Flamethrower;
import dev.laststand.weapon.GrenadeLauncher;
import dev.laststand.weapon.GrenadeListener;
import dev.laststand.weapon.HitscanGun;
import dev.laststand.weapon.HitscanListener;
import dev.laststand.weapon.LauncherSpec;
import dev.laststand.weapon.WeaponVfx;
import dev.laststand.weapon.WeaponItems;
import dev.laststand.weapon.effect.WeaponStyles;
import dev.laststand.zombie.ZombieSpawner;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

public final class LastStandPlugin extends JavaPlugin {
    private Arena arena;
    private ZombieSpawner zombies;
    private Game game;
    private StateStore store;
    private PackManager pack;
    private PacketManager packets;
    private ModelManager modelManager;
    private BuildPieces buildPieces;
    private AmmoBox ammoBox;
    private MapRegistry maps;
    private MapCatalog catalog;
    private MapWorldProvider worlds;
    private LobbyService lobby;
    private BandageHandler bandages;
    private SetupService setup;
    private MapLifecycle lifecycle;
    private MapStudio studio;
    private boolean runtimeStarted;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        catalog = new MapCatalog(this);
        lobby = new LobbyService(this);
        maps = new MapRegistry(this);
        maps.load(getConfig());
        try {
            worlds = MapWorldProviders.create(this, catalog);
        } catch (RuntimeException | LinkageError e) {
            getLogger().severe("Could not initialise map world provider: " + e.getMessage());
            getLogger().log(Level.SEVERE, "Map world provider failure", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        setup = new SetupService(this, lobby, maps, worlds);
        setup.onReady(this::completeSetup);
        registerCommands(false);
        if (!setup.isReady()) {
            getLogger().warning("Last Stand is not set up yet (" + setup.missingSummary()
                    + "). Run /laststand setup to create the lobby, worlds and configuration.");
            return;
        }
        try {
            setup.loadExistingLobby();
        } catch (RuntimeException e) {
            getLogger().severe("Could not load lobby world: " + e.getMessage());
            getLogger().log(Level.SEVERE, "Lobby world load failure", e);
            return;
        }
        startRuntime();
    }

    /** Starts the runtime right after /laststand setup made the server ready. */
    public boolean completeSetup() {
        if (runtimeStarted) return true;
        if (!setup.isReady()) return false;
        return startRuntime();
    }

    /** Boots the full game runtime once the lobby and active map world exist. */
    private boolean startRuntime() {
        if (runtimeStarted) return true;
        try {
            lobby.validate();
        } catch (IllegalStateException e) {
            getLogger().severe("Lobby setup error: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        MapDefinition def;
        try {
            def = maps.active();
        } catch (Exception e) {
            getLogger().severe("No valid map found: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        World world;
        try {
            world = worlds.ensureWorld(def);
        } catch (Exception e) {
            getLogger().severe("Could not load map world for " + def.id() + ": " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        if (lobby.isLobbyWorld(def.worldName())) {
            getLogger().severe("Lobby world '" + lobby.worldName() + "' cannot be the active arena map");
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        if (!worlds.hasSafePlayerSpawn(def, world)) {
            String msg = "Map " + def.id() + " has no safe surface for one of its player spawns near " + def.playerSpawn()
                    + ". Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip, or fix player-spawns in map.yml";
            if (worlds.hasPristine(def)) {
                getLogger().severe(msg);
                getServer().getPluginManager().disablePlugin(this);
                return false;
            }
            getLogger().warning(msg + " (no pristine world found; enabling for setup/import only)");
        }

        PackBootstrap.Result packed = PackBootstrap.init(this);
        modelManager = packed.modelManager();
        pack = new PackManager(this, packed.artifact());
        pack.enable();
        modelManager.setRuntimeAvailable(pack.enabled());
        WeaponItems.setRuntimePackAvailable(pack.enabled());
        if (!pack.enabled() && getConfig().getBoolean("modifiers.enabled", true)) {
            getLogger().warning("Resource pack disabled; Thick Fog's post-effect visual will be inactive.");
        }
        FogVisuals fogVisuals = new FogVisuals(getLogger(), pack::loaded,
                id -> {
                    Player player = Bukkit.getPlayer(id);
                    return player != null && player.isOnline();
                },
                (action, id) -> {
                    Player player = Bukkit.getPlayer(id);
                    if (player == null || !player.isOnline()) return FogVisuals.Result.OFFLINE;
                    boolean sent = Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                            "posteffect " + action + " " + id + " " + FogVisuals.EFFECT);
                    return sent ? FogVisuals.Result.APPLIED : FogVisuals.Result.FAILED;
                });

        boolean disableVanilla = !getConfig().getString("advancements.vanilla", "disable")
                .equalsIgnoreCase("allow");
        AdvancementLockout lockout = new AdvancementLockout(this, world, disableVanilla);
        lockout.install();
        getServer().getPluginManager().registerEvents(lockout, this);

        arena = new Arena(def, world);
        arena.holdChunks(this);
        store = new StateStore(this);
        if (!store.clearLeftoverBlocks(world)) {
            getLogger().severe("Could not persist leftover-block cleanup; disabling to avoid stale block state");
            Bukkit.getPluginManager().disablePlugin(this);
            return false;
        }
        zombies = new ZombieSpawner(this, arena, modelManager);
        AdvancementPacketSender advancementPackets = new AdvancementPacketSender(this);
        game = new Game(this, arena, zombies, store, advancementPackets, fogVisuals, lobby);
        game.packAvailable(pack.enabled());
        store.startFlush(this, world, arena.placed());
        zombies.hooks(game);
        Arsenal arsenal = new Arsenal(this, game::canFire, game::notify, game.bonusOf("off_quickdraw"));
        WeaponVfx vfx = new WeaponVfx(this, modelManager);
        GrenadeLauncher grenade = new GrenadeLauncher(this, zombies, game::canFire, game::notify,
                modelManager, arsenal, vfx, LauncherSpec.GRENADE, game.bonusOf("off_demolitionist"));
        GrenadeLauncher m203 = new GrenadeLauncher(this, zombies, game::canFire, game::notify,
                modelManager, arsenal, vfx, LauncherSpec.M203, game.bonusOf("off_demolitionist"));
        Flamethrower flame = new Flamethrower(this, zombies, game::canFire, game::notify,
                modelManager, arsenal, vfx);
        HitscanGun m9 = new HitscanGun(this, zombies, game::canFire, game::notify, arsenal, vfx,
                WeaponStyles.M9, "M9", Material.PAPER, false,
                new HitscanGun.Defaults(6.0, 30.0, 0.6, 1.0, 0.0, 0.0, 15, 5, 15, 45, 0.5, 1.5),
                game.bonusOf("off_marksman"));
        HitscanGun m1911 = new HitscanGun(this, zombies, game::canFire, game::notify, arsenal, vfx,
                WeaponStyles.M1911, "M1911", Material.PAPER, false,
                new HitscanGun.Defaults(9.0, 32.0, 0.6, 0.6, 0.0, 0.0, 15, 8, 7, 28, 1.0, 1.9),
                game.bonusOf("off_marksman"));
        HitscanGun skorpion = new HitscanGun(this, zombies, game::canFire, game::notify, arsenal, vfx,
                WeaponStyles.SKORPION, "Skorpion", Material.PAPER, true,
                new HitscanGun.Defaults(2.5, 20.0, 0.4, 1.8, 0.12, 1.2, 15, 2, 20, 60, 0.25, 2.2),
                game.bonusOf("off_marksman"));
        game.weapons(grenade, m203, flame, m9, m1911, skorpion);
        ammoBox = new AmmoBox(this, arena, arsenal, game::canFire, game::notify,
                game.bonusOf("util_resupply"));
        game.ammo(arsenal, ammoBox);
        ammoBox.start();
        getServer().getPluginManager().registerEvents(new AmmoBoxListener(ammoBox), this);
        UtilityService utilities = new UtilityService(this, arena, zombies, modelManager,
                game::canFire, game::canTarget, game::utilityNight, game::notify);
        game.utilities(utilities);
        getServer().getPluginManager().registerEvents(new UtilityListener(utilities), this);
        buildPieces = new BuildPieces(this, arena, game::mayEdit);
        buildPieces.start();
        game.buildTool(buildPieces);
        getServer().getPluginManager().registerEvents(buildPieces, this);
        getServer().getPluginManager().registerEvents(new GrenadeListener(grenade, m203), this);
        getServer().getPluginManager().registerEvents(new FlameListener(flame), this);
        getServer().getPluginManager().registerEvents(new HitscanListener(arsenal), this);
        getServer().getPluginManager().registerEvents(
                new BuildListener(arena, game::mayEdit, w -> lobby.isLobbyWorld(w.getName())), this);
        getServer().getPluginManager().registerEvents(new GameListener(game, lobby), this);
        getServer().getPluginManager().registerEvents(new ShopListener(game.shop()), this);
        // Interactive map objects (issue #48): doors and generators declared in map.yml.
        getServer().getPluginManager().registerEvents(game.mapObjects(), this);
        bandages = new BandageHandler(this, game, modelManager,
                game::canFire, p -> !game.canFire(p), game.bonusOf("util_field_dressing"));
        game.bandages(bandages);
        getServer().getPluginManager().registerEvents(bandages, this);
        getServer().getPluginManager().registerEvents(new PerkListener(game), this);
        getServer().getPluginManager().registerEvents(zombies, this);
        getServer().getPluginManager().registerEvents(
                new AdvancementCleanupListener(game::syncAdvancements, game::forgetAdvancements), this);
        packets = new PacketManager(getLogger(),
                uuid -> {
                    // Only the weapon actually held may have its hold timer refreshed (#180):
                    // previously any right-click (placing blocks, using the box, the grenade
                    // launcher) kept both automatic weapons' bursts alive through the grace
                    // window. Bukkit state is not thread-safe, so hop to the main thread.
                    try {
                        Bukkit.getScheduler().runTask(this, () -> {
                            Player player = Bukkit.getPlayer(uuid);
                            if (player == null || !player.isOnline()) return;
                            ItemStack held = player.getInventory().getItemInMainHand();
                            if (flame.isFlamethrower(held)) flame.sawUse(uuid);
                            if (arsenal.gun(held) == skorpion) skorpion.sawUse(uuid);
                        });
                    } catch (RuntimeException ignored) {
                        // Plugin disabled between packet arrival and scheduling; nothing to refresh.
                    }
                },
                game::inMatch);
        try {
            packets.register();
        } catch (RuntimeException | LinkageError e) {
            getLogger().severe("PacketEvents integration failed to start: " + e.getMessage());
            getLogger().log(Level.SEVERE, "PacketEvents registration failure", e);
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        lifecycle = new MapLifecycle(this, arena, zombies, game, store, maps, worlds, lockout, buildPieces, lobby);
        MapValidator mapValidator = new MapValidator(this, maps);
        MapConfigStore mapStore = new MapConfigStore(catalog.mapsDir(), MapDefinition::load,
                mapValidator::validate, getLogger());
        studio = new MapStudio(this, catalog, maps, lifecycle, game, arena, lobby, mapStore, mapValidator);
        getServer().getPluginManager().registerEvents(new AuthorWandListener(studio), this);
        setup.bindRuntime(game, lifecycle);
        runtimeStarted = true;
        registerCommands(true);
        getLogger().info("Active map: " + def.id() + " (" + def.displayName() + ") world=" + world.getName()
                + " lobby=" + lobby.describe());
        return true;
    }

    private void registerCommands(boolean full) {
        CommandDeps deps = new CommandDeps(game, arena, zombies, maps, catalog, lifecycle, ammoBox, this, setup, studio);
        CommandManager commands = full ? new CommandManager(deps) : CommandManager.setupOnly(deps);
        CommandDispatcher dispatcher = new CommandDispatcher(commands, this);
        var command = Objects.requireNonNull(getCommand("laststand"));
        command.setExecutor(dispatcher);
        command.setTabCompleter(dispatcher);
    }

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        // Standard Bukkit hook: lets Multiverse (or a WorldCreator in server config) resolve
        // LastStand as a named void generator without any external generator dependency.
        return new VoidGenerator();
    }

    @Override
    public void onDisable() {
        // Every stage is independent: one throwing stage (e.g. lobby world already unloaded during
        // game.stop()) must not skip chunk release, the final block flush or the HTTP/pack shutdown.
        runDisableStage("preview cleanup", () -> { if (catalog != null) catalog.stopPreviews(); });
        runDisableStage("map studio", () -> { if (studio != null) studio.shutdown(); });
        runDisableStage("bandages", () -> { if (bandages != null) bandages.clearAll(); });
        runDisableStage("build pieces", () -> { if (buildPieces != null) buildPieces.stop(); });
        runDisableStage("packets", () -> {
            if (packets != null) {
                // Bounded second attempt for a genuinely failed removal. The manager keeps the
                // listener flagged and logs if it still fails; there is no further automatic retry.
                packets.unregister();
                packets.unregister();
            }
        });
        runDisableStage("flush task cancel", () -> { if (store != null) store.cancelFlush(); });
        runDisableStage("game stop", () -> { if (game != null) game.stop(); });
        runDisableStage("ammo box", () -> { if (ammoBox != null) ammoBox.stop(); });
        runDisableStage("zombies clear", () -> { if (zombies != null) zombies.clear(); });
        runDisableStage("zombies visuals", () -> { if (zombies != null) zombies.shutdown(); });
        runDisableStage("models", () -> { if (modelManager != null) modelManager.shutdown(); });
        runDisableStage("bettermodel asset listener", BetterModelBootstrap::uninstallModelAssets);
        runDisableStage("arena cleanup", () -> {
            if (arena != null) {
                arena.removePlaced();
                arena.releaseChunks(this);
            }
        });
        runDisableStage("final state flush",
                () -> { if (store != null && arena != null) store.flush(arena.world(), arena.placed()); });
        runDisableStage("pack disable", () -> { if (pack != null) pack.disable(); });
    }

    private void runDisableStage(String name, Runnable stage) {
        try {
            stage.run();
        } catch (RuntimeException | LinkageError e) {
            // LinkageError matters exactly like a RuntimeException here: compileOnly deps
            // (PacketEvents, BetterModel) can be class-unloaded before their touchpoints run,
            // and the later stages (final state flush, pack shutdown) must still execute (#159).
            getLogger().log(Level.SEVERE,
                    "Disable stage '" + name + "' failed; continuing with remaining cleanup", e);
        }
    }
}
