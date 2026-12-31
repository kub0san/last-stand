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
    // Formats > 81 require explicit min_format/max_format (verified on Paper 26.3); %1$d reuses the
    // single DATA_PACK_FORMAT argument for all three fields.
    private static final String PACK_META = """
            {
              "pack": {
                "pack_format": %1$d,
                "min_format": %1$d,
                "max_format": %1$d,
                "description": "Last Stand advancement lockout"
              },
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

    /**
     * The datapack directory the server scans: the <b>level root</b> {@code <level>/datapacks},
     * not {@code <level>/dimensions/minecraft/<world>/datapacks}. On Paper 26.3 each Bukkit world
     * is a dimension folder, and a pack written under the dimension folder is never loaded (#145).
     */
    static java.nio.file.Path packDir(java.nio.file.Path levelRoot) {
        return levelRoot.resolve("datapacks").resolve(PACK_NAME);
    }

    private File packMeta() {
        java.nio.file.Path level = Bukkit.getServer().getLevelDirectory();
        if (level == null) return null;
        return packDir(level).resolve("pack.mcmeta").toFile();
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
        File meta = packMeta();
        if (meta == null) {
            plugin.getLogger().severe("Could not locate the server level directory; advancement lockout pack not installed");
            return;
        }
        try {
            String current = meta.exists() ? Files.readString(meta.toPath()) : null;
            if (PACK_META.equals(current)) return;
            Files.createDirectories(meta.getParentFile().toPath());
            Files.writeString(meta.toPath(), PACK_META);
            removeLegacyDimensionPack();
            reload();
        } catch (IOException e) {
            plugin.getLogger().severe("Could not install the advancement lockout: " + e.getMessage());
        }
    }

    /** Best-effort cleanup of the pre-#145 pack written to the per-dimension datapacks folder. */
    private void removeLegacyDimensionPack() {
        try {
            File legacyMeta = new File(world.getWorldFolder(), "datapacks/" + PACK_NAME + "/pack.mcmeta");
            if (legacyMeta.exists() && legacyMeta.delete()) {
                File packDir = legacyMeta.getParentFile();
                File datapacks = packDir.getParentFile();
                if (packDir != null) packDir.delete();
                if (datapacks != null && datapacks.list() != null && datapacks.list().length == 0) datapacks.delete();
            }
        } catch (RuntimeException ignored) {
            // Cleanup of an inert legacy folder must never break installation.
        }
    }

    private void removeLockout() {
        File meta = packMeta();
        if (meta == null || !meta.exists()) return;
        if (meta.delete()) {
            File dir = meta.getParentFile();
            if (dir != null) dir.delete();
            reload();
        }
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
