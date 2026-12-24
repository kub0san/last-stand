package dev.laststand;

import dev.laststand.arena.Arena;
import dev.laststand.arena.ArenaWorld;
import dev.laststand.arena.BuildListener;
import dev.laststand.arena.BuildPieces;
import dev.laststand.game.AdvancementLockout;
import dev.laststand.game.Game;
import dev.laststand.game.GameListener;
import dev.laststand.game.ShopListener;
import dev.laststand.model.ModelManager;
import dev.laststand.pack.PackBootstrap;
import dev.laststand.pack.PackManager;
import dev.laststand.packet.PacketSupport;
import dev.laststand.store.StateStore;
import dev.laststand.weapon.FlameListener;
import dev.laststand.weapon.Flamethrower;
import dev.laststand.weapon.GrenadeLauncher;
import dev.laststand.weapon.GrenadeListener;
import dev.laststand.zombie.ZombieSpawner;
import java.util.Objects;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

public final class LastStandPlugin extends JavaPlugin {
    private Arena arena;
    private ZombieSpawner zombies;
    private Game game;
    private StateStore store;
    private PackManager pack;
    private ModelManager modelManager;
    private BuildPieces buildPieces;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        World world = ArenaWorld.ensure(this, getConfig());
        if (world == null) {
            getLogger().severe("Configured world is not loaded (set world: auto to let the plugin create one)");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // Never throws: a pack failure logs and disables distribution only.
        PackBootstrap.Result packed = PackBootstrap.init(this);
        modelManager = packed.modelManager();
        pack = new PackManager(this, packed.artifact());
        pack.enable();
        modelManager.setRuntimeAvailable(pack.enabled());
        // Chat line, filter data pack and revoke listener; the screen itself stays openable.
        boolean disableVanilla = !getConfig().getString("advancements.vanilla", "disable")
                .equalsIgnoreCase("allow");
        AdvancementLockout lockout = new AdvancementLockout(this, world, disableVanilla);
        lockout.install();
        getServer().getPluginManager().registerEvents(lockout, this);
        arena = new Arena(world, getConfig());
        arena.holdChunks(this);
        // After holdChunks, so leftover blocks from a crash are in loaded chunks.
        store = new StateStore(this);
        store.clearLeftoverBlocks(world);
        zombies = new ZombieSpawner(this, arena, modelManager);
        game = new Game(this, arena, zombies, store);
        store.startFlush(this, world, arena.placed());
        zombies.hooks(game);
        GrenadeLauncher grenade = new GrenadeLauncher(this, zombies, game::canFire, game::notify,
                modelManager);
        Flamethrower flame = new Flamethrower(this, zombies, game::canFire, game::notify,
                modelManager);
        game.weapons(grenade, flame);
        buildPieces = new BuildPieces(this, arena, game::mayEdit);
        buildPieces.start();
        game.buildTool(buildPieces);
        getServer().getPluginManager().registerEvents(buildPieces, this);
        getServer().getPluginManager().registerEvents(new GrenadeListener(grenade), this);
        getServer().getPluginManager().registerEvents(new FlameListener(flame), this);
        getServer().getPluginManager().registerEvents(new BuildListener(arena, game::mayEdit), this);
        getServer().getPluginManager().registerEvents(new GameListener(game), this);
        getServer().getPluginManager().registerEvents(new ShopListener(game), this);
        getServer().getPluginManager().registerEvents(zombies, this);
        PacketSupport.install(this, flame::sawUse, game::inMatch);
        DevCommand dev = new DevCommand(arena, zombies, game, getConfig().getBoolean("map-presets", true));
        var command = Objects.requireNonNull(getCommand("laststand"));
        command.setExecutor(dev);
        command.setTabCompleter(dev);
    }

    @Override
    public void onDisable() {
        if (buildPieces != null) buildPieces.stop();
        PacketSupport.uninstall();
        if (store != null) store.cancelFlush();
        if (game != null) game.stop();
        if (zombies != null) zombies.clear();
        if (modelManager != null) modelManager.shutdown();
        if (arena != null) arena.removePlaced();
        // Leftover entries for players who never reconnect are kept on purpose, so their items are not lost.
        if (store != null && arena != null) store.flush(arena.world(), arena.placed());
        if (pack != null) pack.disable();
    }
}
