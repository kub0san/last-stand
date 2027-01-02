package dev.laststand.map;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class MapIds {
    public static final String DEFAULT = "mine";
    /** Maps installed from the plugin jar on clean setups. */
    public static final List<String> BUNDLED = List.of("warehouse", "mine");
    private static final Pattern VALID = Pattern.compile("[a-z0-9_-]{1,32}");

    public static String normalize(String raw) {
        return raw == null ? null : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValid(String id) {
        return id != null && VALID.matcher(id).matches();
    }

    public static String requireValid(String raw) {
        String id = normalize(raw);
        if (!isValid(id)) {
            throw new IllegalArgumentException("Invalid map id '" + raw + "' (use [a-z0-9_-], max 32 chars)");
        }
        return id;
    }

    public static boolean isSafeFolderName(String name) {
        return name != null && !name.isEmpty()
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && !name.contains("..") && isValid(normalize(name));
    }

    /**
     * World/folder names use a more permissive rule than map ids: the default
     * {@code laststand_<id>} prefix is 10 chars, so a valid 32-char id yields a 42-char world
     * name that the old 32-char id regex wrongly rejected (#138). Allows the characters Paper and
     * common world managers (Multiverse) use, with no path separators or parent traversal.
     */
    private static final Pattern VALID_WORLD_NAME =
            Pattern.compile("[A-Za-z0-9._ -]{1,64}");

    public static boolean isValidWorldName(String name) {
        if (name == null || name.isBlank()) return false;
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.contains("..")) return false;
        return VALID_WORLD_NAME.matcher(name).matches();
    }

    private MapIds() {}
}
