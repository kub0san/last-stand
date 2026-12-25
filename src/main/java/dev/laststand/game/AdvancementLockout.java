package dev.laststand.game;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.plugin.Plugin;

/**
 * Vanilla advancement lockout in layers, each honest about what it achieves:
 * the world gamerule hides the chat line, a filter data pack blocks the advancement
 * files themselves, and the done-event listener revokes anything already awarded.
 * The advancement screen stays openable (there is no Bukkit event for it); with the
 * filter loaded it is empty, otherwise it is a museum of what happened before.
 */
public final class AdvancementLockout implements Listener {
    /** Data pack format for 26.3: version.json pack_version.data_major. Update per MC version. */
    private static final int DATA_PACK_FORMAT = 121;
    private static final String PACK_NAME = "laststand-lockout";
    private static final String PACK_META = """
            {
              "pack": { "pack_format": %d, "description": "Last Stand advancement lockout" },
              "filter": { "block": [ { "namespace": "minecraft", "path": "advancement/.*" } ] }
            }
            """.formatted(DATA_PACK_FORMAT);

    private final Plugin plugin;
    private volatile World world;
    private final boolean disableVanilla;

    public AdvancementLockout(Plugin plugin, World world, boolean disableVanilla) {
        this.plugin = plugin;
        this.world = world;
        this.disableVanilla = disableVanilla;
    }

    public void rebind(World newWorld) {
        this.world = newWorld;
        install();
    }

    /** Call once on enable: applies the gamerule and installs or removes the filter pack. */
    @SuppressWarnings("removal") // the gamerule is deprecated in 26.3; the filter pack is the real lockout
    public void install() {
        if (!disableVanilla) {
            // Our original value is not known after a restart, so revert to the vanilla default.
            world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, true);
            removeLockout();
            return;
        }
        // Chat line off even when the pack cannot load.
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        File dir = new File(world.getWorldFolder(), "datapacks/" + PACK_NAME);
        File meta = new File(dir, "pack.mcmeta");
        try {
            String current = meta.exists() ? Files.readString(meta.toPath()) : null;
            if (PACK_META.equals(current)) return;
            Files.createDirectories(dir.toPath());
            Files.writeString(meta.toPath(), PACK_META);
            reload();
        } catch (IOException e) {
            plugin.getLogger().severe("Could not install the advancement lockout: " + e.getMessage());
        }
    }

    private void removeLockout() {
        File meta = new File(world.getWorldFolder(), "datapacks/" + PACK_NAME + "/pack.mcmeta");
        if (!meta.exists()) return;
        if (meta.delete()) reload();
    }

    /** Data packs load with the world: reload once, but only when nobody is online to disturb. */
    private void reload() {
        if (!Bukkit.getOnlinePlayers().isEmpty()) {
            plugin.getLogger().warning("Advancement lockout changed; run /reload or restart to apply it");
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getServer().reloadData());
    }

    @EventHandler
    public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
        if (!disableVanilla) return;
        // The pack and gamerule are per world; this listener is server-wide.
        if (!event.getPlayer().getWorld().equals(world)) return;
        Advancement advancement = event.getAdvancement();
        // Only vanilla: our own or another pack's advancement must not be revoked.
        if (!"minecraft".equals(advancement.getKey().getNamespace())) return;
        // The full filter keeps the recipe book out too; do not churn its ~1750 entries here.
        if (advancement.getKey().getKey().startsWith("recipes/")) return;
        event.message(null);
        AdvancementProgress progress = event.getPlayer().getAdvancementProgress(advancement);
        for (String criterion : List.copyOf(progress.getAwardedCriteria())) {
            progress.revokeCriteria(criterion);
        }
    }
}
