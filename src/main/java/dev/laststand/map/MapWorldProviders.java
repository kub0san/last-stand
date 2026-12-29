package dev.laststand.map;

import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/** Selects a world provider from config without requiring any optional world plugin for the default. */
public final class MapWorldProviders {
    static final String PAPER = "paper";
    static final String MULTIVERSE = "multiverse";
    static final String OWN_GENERATOR = "LastStand";
    static final String VOIDGEN = "VoidGen";

    private MapWorldProviders() {}

    /** Missing/blank defaults to native Paper; unknown names fail rather than silently switching providers. */
    static String providerId(String raw) {
        String id = raw == null || raw.isBlank() ? PAPER : raw.trim().toLowerCase(Locale.ROOT);
        if (!id.equals(PAPER) && !id.equals(MULTIVERSE)) {
            throw new IllegalArgumentException("Unknown world-provider '" + raw + "'. Use 'paper' or 'multiverse'.");
        }
        return id;
    }

    /** Generator used only when Multiverse creates a fresh LastStand void map or imports a previously generated one. */
    static String multiverseGenerator(String raw, boolean voidGenEnabled) {
        String id = raw == null || raw.isBlank() ? OWN_GENERATOR : raw.trim().toLowerCase(Locale.ROOT);
        if (id.equals("laststand")) return OWN_GENERATOR;
        if (id.equals("voidgen")) {
            if (!voidGenEnabled) {
                throw new IllegalStateException("multiverse.generator: VoidGen requires the VoidGen plugin; install it, choose LastStand, or set world-provider: paper");
            }
            return VOIDGEN;
        }
        throw new IllegalArgumentException("Unknown multiverse.generator '" + raw + "'. Use 'LastStand' or 'VoidGen'.");
    }

    public static MapWorldProvider create(JavaPlugin plugin, MapCatalog catalog) {
        String id = providerId(plugin.getConfig().getString("world-provider", PAPER));
        if (id.equals(PAPER)) return new MapWorldManager(plugin, catalog);

        var plugins = Bukkit.getPluginManager();
        if (!plugins.isPluginEnabled("Multiverse-Core")) {
            throw new IllegalStateException("world-provider: multiverse requires the Multiverse-Core plugin; install it or set world-provider: paper");
        }
        String generator = multiverseGenerator(plugin.getConfig().getString("multiverse.generator", OWN_GENERATOR),
                plugins.isPluginEnabled(VOIDGEN));
        return new MultiverseMapWorldProvider(plugin, catalog, generator);
    }
}
