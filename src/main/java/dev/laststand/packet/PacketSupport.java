package dev.laststand.packet;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.plugin.Plugin;

/**
 * Optional PacketEvents layer with no PacketEvents imports of its own, so the plugin still
 * enables when it is absent. Logs exactly one line either way.
 */
public final class PacketSupport {
    private static boolean installed;

    private PacketSupport() {}

    public static void install(Plugin plugin, Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        if (plugin.getServer().getPluginManager().getPlugin("packetevents") == null) {
            plugin.getLogger().info("PacketEvents not found - using Bukkit events only");
            return;
        }
        try {
            installed = PacketEventsHook.install(plugin, onUse, inMatch);
        } catch (LinkageError | RuntimeException e) {
            installed = false;
        }
        plugin.getLogger().info(installed
                ? "PacketEvents hooked - packet input and advancement suppression on"
                : "PacketEvents present but incompatible - using Bukkit events only");
    }

    public static void uninstall() {
        if (!installed) return;
        PacketEventsHook.uninstall();
        installed = false;
    }
}
