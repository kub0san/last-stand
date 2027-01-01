package dev.laststand.map;

import java.util.Objects;
import org.bukkit.Material;

/**
 * One block placement: a material plus optional block-state properties in the Minecraft
 * property syntax (for example {@code facing=north,half=top}). Properties are kept as text so
 * blueprints stay pure data that unit tests and preview tools can read without a running server;
 * the Bukkit flush validates them by asking the server to parse the data string.
 */
public record BlockSpec(Material material, String props) {
    public BlockSpec {
        Objects.requireNonNull(material, "material");
        props = normalize(props);
    }

    public static BlockSpec plain(Material material) {
        return new BlockSpec(material, "");
    }

    public static BlockSpec of(Material material, String props) {
        return new BlockSpec(material, props);
    }

    public boolean hasProps() {
        return !props.isEmpty();
    }

    /** Full Minecraft block-data string, e.g. {@code minecraft:oak_stairs[facing=north,half=top]}. */
    public String dataString() {
        String key = material.getKey().getKey();
        return hasProps() ? "minecraft:" + key + "[" + props + "]" : "minecraft:" + key;
    }

    /** Parses a comma-separated property string into a map keyed by property name (empty when plain). */
    public java.util.Map<String, String> propertyMap() {
        if (props.isEmpty()) return java.util.Map.of();
        java.util.LinkedHashMap<String, String> out = new java.util.LinkedHashMap<>();
        for (String pair : props.split(",")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            out.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }
        return out;
    }

    private static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("[")) s = s.substring(1);
        if (s.endsWith("]")) s = s.substring(0, s.length() - 1);
        return s.trim();
    }
}
